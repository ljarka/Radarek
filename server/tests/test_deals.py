import json
import tempfile
import unittest
from datetime import timedelta
from pathlib import Path

from radarek import deals
from radarek.api import create_app
from radarek.model import now_utc
from radarek.scanner import WARSAW, Scanner
from radarek.sources.base import SourceError
from radarek.store import Store

from .helpers import fixture
from .test_server import OneFlight


def trip(destination, price, origin="POZ"):
    return {"origin": origin, "destination": destination, "price": price}


def days(*prices):
    return [{"date": f"2026-01-{index + 1:02}", "price": price} for index, price in enumerate(prices)]


def find(current, history=None):
    return deals.find(current, lambda offer: (history or {}).get(offer["destination"], []), "2026-02-01")


class RuleTest(unittest.TestCase):
    def reason(self, price, *earlier):
        deal = deals.judge(trip("BGY", price), days(*earlier))
        return deal and deal["reason"]

    def test_a_deal_is_clearly_below_the_usual_price(self):
        self.assertEqual("BELOW_USUAL", self.reason(140, *[200] * 7))
        self.assertIsNone(self.reason(141, *[200] * 6, 130))

    def test_the_lowest_price_so_far_must_also_be_noticeably_lower(self):
        self.assertEqual("LOWEST_YET", self.reason(180, *[200] * 7))
        self.assertIsNone(self.reason(199, *[200] * 7))

    def test_a_short_history_says_nothing_about_the_usual_price(self):
        self.assertIsNone(self.reason(10, *[200] * 6))

    def test_a_new_route_is_only_compared_with_other_destinations(self):
        current = [trip(f"A{chr(65 + index)}A", 100 + index) for index in range(20)]
        found = find(current)["deals"]
        self.assertEqual(["AAA", "ABA"], [deal["offer"]["destination"] for deal in found])
        self.assertEqual({"AMONG_CHEAPEST"}, {deal["reason"] for deal in found})

    def test_a_usual_price_is_never_shown_as_a_deal(self):
        found = find([trip("BGY", 100)], {"BGY": days(*[100] * 7)})
        self.assertEqual([], found["deals"])
        self.assertEqual([100], [offer["price"] for offer in found["cheapest"]])

    def test_the_best_origin_represents_a_destination(self):
        found = find([trip("BGY", 100), trip("BGY", 90, "WMI")], {"BGY": days(*[200] * 7)})
        self.assertEqual([("WMI", 90)], [(deal["offer"]["origin"], deal["offer"]["price"]) for deal in found["deals"]])
        self.assertEqual(1, found["destinations"])


class ExploringTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.store = Store(Path(directory.name) / "radarek.db")
        self.source = OneFlight()
        self.scanner = Scanner(self.store, [self.source], interval_hours=3)
        self.http = create_app(self.store, self.scanner, "secret", [self.source]).test_client()
        self.http.environ_base["HTTP_AUTHORIZATION"] = "Bearer secret"
        self.http.put("/v1/queries", json={"queries": [], "home": ["WAW"]})

    def explore_again(self):
        self.store.set_explored("WAW", now_utc() - timedelta(hours=4))
        return self.scanner.explore_next()

    def remember(self, price, days_ago, source="one"):
        then = now_utc() - timedelta(days=days_ago)
        self.store.record_route_days([[{**trip("BCN", price, "WAW"), "sourceId": source}]], then.astimezone(WARSAW).date(), then)

    def test_every_home_airport_is_explored_once_per_interval(self):
        self.http.put("/v1/queries", json={"queries": [], "home": ["WAW", "POZ"]})
        self.assertEqual([True, True, False], [self.scanner.explore_next() for _ in range(3)])

    def test_an_older_app_does_not_change_the_airports(self):
        self.http.put("/v1/queries", json={"queries": []})
        self.assertEqual(["WAW"], self.scanner.home())
        self.assertEqual(400, self.http.put("/v1/queries", json={"queries": [], "home": ["../x"]}).status_code)

    def test_a_deal_is_found_without_a_watch_rule(self):
        for days_ago in range(1, 8):
            self.remember(400, days_ago)
        self.scanner.explore_next()
        found = self.http.get("/v1/deals").json
        [deal] = found["deals"]
        self.assertEqual(200, deal.pop("offer")["price"])
        self.assertEqual({"reason": "BELOW_USUAL", "usualPrice": 400, "daysSeen": 7}, deal)
        self.assertIsNotNone(found["checkedAt"])
        history = self.http.get("/v1/routes/WAW/BCN").json
        self.assertEqual((8, 400, [200]), (len(history["days"]), history["usualPrice"], [t["price"] for t in history["trips"]]))

    def test_a_source_is_compared_only_with_itself(self):
        for days_ago in range(1, 8):
            self.remember(400, days_ago, "other")
        self.scanner.explore_next()
        self.assertNotIn("BELOW_USUAL", [deal["reason"] for deal in self.http.get("/v1/deals").json["deals"]])
        self.assertEqual(400, self.http.get("/v1/routes/WAW/BCN").json["usualPrice"])

    def test_history_from_before_sources_is_kept(self):
        with self.store._open() as db:
            db.execute("CREATE TABLE route_days (origin, destination, day, lowest, seen_at, body)")
            db.execute("INSERT INTO route_days VALUES ('WAW', 'BCN', '2026-12-01', 99, '2026-12-01T10:00:00Z', '[]')")
        Store(self.store.file)
        self.assertEqual([{"date": "2026-12-01", "price": 99}], Store(self.store.file).route_days("WAW", "BCN", source="ryanair"))

    def test_answers_have_the_fields_the_app_reads(self):
        self.scanner.explore_next()
        for address, name in (("/v1/deals", "server/deals.json"), ("/v1/routes/WAW/BCN", "server/route.json")):
            ours, theirs = self.http.get(address).json, json.loads(fixture(name))
            self.assertEqual(theirs.keys(), ours.keys())
            for part in ("deals", "days"):
                if part in theirs:
                    self.assertEqual(theirs[part][0].keys(), ours[part][0].keys())

    def test_a_deal_has_the_price_of_now_and_the_history_the_lowest_of_the_day(self):
        self.scanner.explore_next()
        self.source.price = 300.0
        self.explore_again()
        self.assertEqual(300, self.http.get("/v1/deals").json["cheapest"][0]["price"])
        self.assertEqual([200], [day["price"] for day in self.http.get("/v1/routes/WAW/BCN").json["days"]])

    def test_found_trips_are_not_sent_to_the_phone_one_by_one(self):
        self.scanner.explore_next()
        self.assertEqual([], self.http.get("/v1/changes").json["offers"])

    def test_old_prices_and_refusals_give_no_deals(self):
        self.remember(50, 2)
        self.source.error = SourceError("BLOCKED_403", "HTTP 403", 403)
        self.scanner.explore_next()
        found = self.http.get("/v1/deals").json
        self.assertEqual((None, [], []), (found["checkedAt"], found["deals"], found["cheapest"]))

    def test_a_route_needs_two_airport_codes(self):
        self.assertEqual(400, self.http.get("/v1/routes/waw/BCN").status_code)


if __name__ == "__main__":
    unittest.main()
