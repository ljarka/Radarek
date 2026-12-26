import json
import tempfile
import threading
import unittest
from datetime import timedelta
from pathlib import Path

from radarek.api import create_app
from radarek.config import access_token
from radarek.model import instant, now_utc
from radarek.scanner import Scanner, resting_until
from radarek.sources.base import Found, Source, SourceError, make_offer
from radarek.store import PAGE, Store

from .helpers import fixture

QUERY = {"origins": ["WAW"], "destinations": [], "minTripDays": 1, "maxTripDays": 5, "departWeekdays": []}


class OneFlight(Source):
    """Always finds the same flight, for [price]."""

    id = "one"
    name = "One"
    airlines = frozenset({"FR"})
    price = 200.0
    error = None
    asked = 0

    def collect(self, query, today):
        self.asked += 1
        depart = now_utc().replace(tzinfo=None) + timedelta(days=10)
        offer = make_offer(self.id, "FR", "WAW", "BCN", depart, depart + timedelta(days=3), self.price, "PLN", "https://x")
        return Found([] if self.error else [offer], self.error)


class ServerTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.directory = Path(directory.name)
        self.store = Store(self.directory / "radarek.db")
        self.source = OneFlight()
        self.scanner = Scanner(self.store, [self.source], interval_hours=3)
        self.http = create_app(self.store, self.scanner, "secret", [self.source]).test_client()
        self.http.environ_base["HTTP_AUTHORIZATION"] = "Bearer secret"

    def changes(self, after=None):
        return self.http.get("/v1/changes", query_string={"after": after} if after else {}).json

    def test_every_address_needs_the_key(self):
        for key in ("", "Bearer wrong", "secret", "Bearer secre\u0142"):
            answer = self.http.get("/v1/health", environ_overrides={"HTTP_AUTHORIZATION": key.encode().decode("latin-1")})
            self.assertEqual(401, answer.status_code)

    def test_key_is_made_once_and_only_readable_by_the_server(self):
        token = access_token(self.directory)
        self.assertGreaterEqual(len(token), 32)
        self.assertEqual(token, access_token(self.directory))
        self.assertEqual(0o600, (self.directory / "token").stat().st_mode & 0o777)

    def test_answers_have_the_fields_the_app_reads(self):
        self.http.post("/v1/search", json=QUERY)
        ours, theirs = self.changes(), json.loads(fixture("server/changes.json"))
        self.assertEqual(theirs.keys(), ours.keys())
        self.assertEqual(theirs["offers"][0].keys(), ours["offers"][0].keys())
        self.assertEqual(theirs["runs"][0].keys(), ours["runs"][0].keys())
        health = self.http.get("/v1/health").json
        self.assertEqual(
            [{"id": "one", "name": "One", "trust": "EXPERIMENTAL", "enabled": True, "lastStatus": "OK"}], health["sources"]
        )

    def test_search_answers_at_once_and_is_kept(self):
        found = self.http.post("/v1/search", json=QUERY).json
        self.assertEqual([200.0], [offer["price"] for offer in found["offers"]])
        self.assertEqual("OK", found["runs"][0]["status"])
        self.assertEqual(1, len(self.changes()["offers"]))

    def test_a_long_search_is_joined_not_repeated(self):
        going = threading.Event()
        collect = self.source.collect
        self.source.collect = lambda query, today: going.wait(5) and collect(query, today)
        self.http.put("/v1/queries", json={"queries": [QUERY]})
        for _ in range(2):
            answer = self.http.post("/v1/search?wait=0", json=QUERY)
            self.assertEqual((202, {"searching": True}), (answer.status_code, answer.json))
        going.set()
        self.scanner.check_next()
        self.assertEqual(200.0, self.http.post("/v1/search?wait=5", json=QUERY).json["offers"][0]["price"])
        self.assertEqual(200, self.http.post("/v1/search?wait=5", json=QUERY).status_code)
        self.assertEqual(1, self.source.asked)
        self.assertFalse(self.scanner.check_next(), "The saved search has just been checked")

    def test_a_failed_search_can_be_asked_again(self):
        collect, self.source.collect = self.source.collect, lambda query, today: 1 / 0
        self.assertEqual(500, self.http.post("/v1/search?wait=5", json=QUERY).status_code)
        self.source.collect = collect
        self.assertEqual(200, self.http.post("/v1/search?wait=5", json=QUERY).status_code)

    def test_changes_continue_from_the_cursor(self):
        self.http.post("/v1/search", json=QUERY)
        first = self.changes()
        self.assertEqual([], self.changes(first["next"])["offers"])
        self.source.price = 150.0
        self.http.post("/v1/search", json=QUERY)
        self.assertEqual([150.0], [offer["price"] for offer in self.changes(first["next"])["offers"]])

    def test_unchanged_price_is_not_repeated_but_the_run_is(self):
        for _ in range(3):
            self.http.post("/v1/search", json=QUERY)
        self.assertEqual((1, 3), tuple(len(self.changes()[name]) for name in ("offers", "runs")))

    def test_a_new_database_sends_everything_again(self):
        self.http.post("/v1/search", json=QUERY)
        self.assertEqual(1, len(self.changes("0ld-900-900")["offers"]))
        self.assertEqual(400, self.http.get("/v1/changes?after=nonsense").status_code)

    def test_long_history_comes_in_pages(self):
        offer = self.http.post("/v1/search", json=QUERY).json["offers"][0]
        run = self.changes()["runs"][0]
        many = [{**offer, "price": float(price)} for price in range(1, PAGE + 10)]
        self.store.record(many, run, now_utc())
        page = self.changes()
        self.assertTrue(page["hasMore"])
        rest = self.changes(page["next"])
        self.assertFalse(rest["hasMore"])
        self.assertEqual(PAGE + 10, len(page["offers"]) + len(rest["offers"]))

    def test_saved_searches_are_repeated_when_due(self):
        answer = self.http.put("/v1/queries", json={"queries": [QUERY, {"origins": []}]}).json
        self.assertEqual((1, [1]), (answer["accepted"], [item["index"] for item in answer["rejected"]]))
        self.assertTrue(self.scanner.check_next())
        self.assertFalse(self.scanner.check_next())
        # The same list again does not start everything over.
        self.http.put("/v1/queries", json={"queries": [QUERY]})
        self.assertFalse(self.scanner.check_next())
        self.scanner.interval = timedelta(seconds=-5)
        self.scanner.jobs.clear()
        self.assertTrue(self.scanner.check_next())
        self.http.put("/v1/queries", json={"queries": []})
        self.assertFalse(self.scanner.check_next())
        self.assertEqual(2, self.source.asked)

    def test_a_refused_source_rests(self):
        self.source.error = SourceError("BLOCKED_403", "HTTP 403", 403)
        self.http.post("/v1/search", json=QUERY)
        run = self.http.post("/v1/search", json=QUERY).json["runs"][0]
        self.assertEqual(1, self.source.asked)
        self.assertEqual("BLOCKED_403", run["status"])
        self.assertIn("Przerwa do", run["errorMessage"])

    def test_rest_doubles_with_every_refusal(self):
        now = now_utc()
        run = {"status": "RATE_LIMITED_429", "ranAt": instant(now)}
        hours = [round((resting_until([run] * count, now) - now) / timedelta(hours=1)) for count in (1, 2, 3, 9)]
        self.assertEqual([1, 2, 4, 24], hours)
        self.assertIsNone(resting_until([{**run, "status": "OK"}, run], now))

    def test_wrong_searches_are_refused(self):
        wrong = [None, [], {}, {"origins": []}, {"origins": ["waw"]}, {"origins": ["WAW&x"]}, {"origins": "WAW"}]
        wrong += [{**QUERY, "monthsAhead": 900}, {**QUERY, "exactDepart": "soon"}, {**QUERY, "departWeekdays": ["PIĄTEK"]}]
        for body in wrong:
            self.assertEqual(400, self.http.post("/v1/search", json=body).status_code, body)
            self.assertEqual(0, self.http.put("/v1/queries", json={"queries": [body]}).json["accepted"], body)
        self.assertEqual(0, self.source.asked)

    def test_ideas_keep_the_text_of_the_phone_and_the_answer_of_the_server(self):
        idea = json.loads(fixture("server/ideas.json"))["ideas"][0]
        saved = self.http.post("/v1/ideas", json={"ideas": [idea]}).json["ideas"]
        self.assertEqual([idea], saved)
        self.assertTrue(self.store.answer_idea("a", "DONE", "Jest"))
        changed = self.http.post("/v1/ideas", json={"ideas": [{**idea, "text": "Mapa", "status": "NEW"}]}).json["ideas"]
        self.assertEqual([{**idea, "text": "Mapa", "status": "DONE", "reply": "Jest"}], changed)
        self.assertEqual([], self.http.post("/v1/ideas", json={"ideas": [{**idea, "deleted": True}]}).json["ideas"])
        self.assertFalse(self.store.answer_idea("a", "DONE", None))
        self.assertEqual(400, self.http.post("/v1/ideas", json={"ideas": [{"id": "x"}]}).status_code)
        long = {**idea, "id": "long", "text": "a" * 4001}
        self.assertEqual(400, self.http.post("/v1/ideas", json={"ideas": [long]}).status_code)
