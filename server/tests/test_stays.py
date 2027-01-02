import json
import tempfile
import unittest
from datetime import date, timedelta
from pathlib import Path

from radarek.api import create_app
from radarek.config import StayService
from radarek.model import BLOCKED, NETWORK_ERROR, RATE_LIMITED, now_utc
from radarek.rates import Rates
from radarek.scanner import Scanner
from radarek.sources.base import SourceError
from radarek.sources.history_stays import HistoryStays
from radarek.stay_scan import StayScanner, judge, scanned_areas, weekends
from radarek.stays import AREAS, BOX_KM, MOST_BOXES, Listing, Party, Stays, StaySource, compare, similar_to
from radarek.store import Store

from .helpers import fixture

NBP = json.dumps([{"rates": [{"code": "EUR", "mid": 4.0}]}])
APP_AREAS = Path(__file__).parents[2] / "core/ui/src/main/res/raw/stay_areas.json"
FRIDAY = weekends(now_utc().date())[0]
TATRY = (49.29, 19.95)


def stay(id="a1", price=200.0, rating=5.0, reviews=50, at=TATRY, kind="HOTEL", party=Party(FRIDAY, 2, 2)):
    return {
        "id": id, "name": f"Willa {id}", "kind": kind, "place": "Zakopane", "lat": at[0], "lon": at[1], "area": None,
        "rating": rating, "reviews": reviews, "photo": None, "checkIn": party.check_in.isoformat(), "nights": party.nights,
        "total": price * party.nights, "perNight": price, "site": "Booking", "breakfast": False, "freeCancellation": True,
        "amenities": [], "similarPerNight": None, "similarCount": 0,
    }  # fmt: skip


class Village(StaySource):
    """Six similar places for 300 and one for [price]."""

    id = "village"
    name = "Village"
    page = 21
    price = 200.0
    error = None
    asked = 0

    def owns(self, id):
        return id.startswith("a")

    def _listings(self, party):
        self.asked += 1
        if self.error:
            raise self.error
        prices = [self.price] + [300.0] * 6
        offer = {"site": "Booking", "breakfast": False, "freeCancellation": True, "url": "https://x"}
        return [
            Listing(stay(f"a{n}", price, party=party), [offer | {"total": price * party.nights, "perNight": price}])
            for n, price in enumerate(prices)
        ]

    def in_box(self, box, party, max_per_night=None):
        return [one for one in self._listings(party) if box.south <= one.stay["lat"] < box.north]

    def one(self, id, party):
        return next(one for one in self._listings(party) if one.stay["id"] == id)


class StaysTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.store = Store(Path(directory.name) / "radarek.db")
        self.source = Village()
        self.stays = Stays([self.source], self.store)
        self.scanner = StayScanner(self.stays)
        self.http = self.client(self.scanner)

    def client(self, scanner):
        http = create_app(self.store, Scanner(self.store, [], 3), "secret", [], scanner).test_client()
        http.environ_base["HTTP_AUTHORIZATION"] = "Bearer secret"
        return http

    def remember(self, price, days, place="a0"):
        today = now_utc().date()
        for ago in range(1, days + 1):
            self.store.record_stays({place: price}, FRIDAY.isoformat(), "2-2", today - timedelta(days=ago))

    def search(self, **changes):
        body = {"areas": ["tatry"], "checkIn": FRIDAY.isoformat(), "nights": 2, "adults": 2}
        return self.http.post("/v1/stays/search", json=body | changes)

    def scan_tatry(self):
        self.scanner._look("tatry", Party(FRIDAY, 2, 2), now_utc())

    def test_search_compares_with_similar_places(self):
        found = self.search().json
        cheap = next(one for one in found["stays"] if one["id"] == "a0")
        self.assertEqual((7, "tatry", 300.0, 6), (len(found["stays"]), cheap["area"], cheap["similarPerNight"], cheap["similarCount"]))
        self.assertEqual({"id": "village", "name": "Village", "status": "OK", "history": True}, found["source"])
        asked = self.source.asked
        self.search()
        self.assertEqual(asked, self.source.asked, "the same question again is answered from memory")

    def test_a_class_apart_is_not_similar(self):
        others = [stay(f"b{n}", 900.0) for n in range(9)]
        self.assertEqual([], similar_to(stay(), others))
        self.assertEqual([], similar_to(stay(rating=None), [stay(f"b{n}") for n in range(9)]))
        self.assertEqual([], similar_to(stay(), [stay(f"b{n}", kind="APARTMENT") for n in range(9)]))

    def test_wrong_questions_are_refused(self):
        for wrong in ({"areas": ["mars"]}, {"areas": []}, {"areas": list(AREAS)}, {"nights": 0}, {"adults": True},
                      {"checkIn": "2020-01-01"}, {"checkIn": 5}, {"children": [40]}):  # fmt: skip
            self.assertEqual(400, self.search(**wrong).status_code, wrong)
        self.assertEqual(400, self.http.post("/v1/stays/places/zzz", json={"checkIn": FRIDAY.isoformat()}).status_code)

    def test_without_a_source_stays_are_off(self):
        http = self.client(StayScanner(Stays([], self.store)))
        self.assertEqual(409, http.get("/v1/stays/deals").status_code)
        self.assertIsNone(http.get("/v1/health").json["stays"])

    def test_a_blocked_key_stops_every_question_and_keeps_the_history(self):
        self.scan_tatry()
        self.source.error = SourceError(BLOCKED, "HTTP 403", 403)
        party = {"checkIn": FRIDAY.isoformat()}
        self.assertEqual(BLOCKED, self.http.post("/v1/stays/places/a0", json=party).json["error"]["status"])
        asked = self.source.asked
        self.source.error = None
        again = Stays([self.source], self.store)  # also after a restart
        answer = self.client(StayScanner(again)).post("/v1/stays/places/a0", json=party).json
        self.assertEqual(asked, self.source.asked)
        self.assertEqual((BLOCKED, 1), (answer["source"]["status"], len(answer["history"])))
        self.assertEqual(1, len(self.http.get("/v1/stays/deals").json["deals"]))
        self.assertEqual(BLOCKED, self.search().json["error"]["status"])

    def test_too_many_requests_mean_a_rest_and_a_broken_network_does_not(self):
        self.source.error = SourceError(NETWORK_ERROR, "HTTP 500", 500)
        self.assertEqual(NETWORK_ERROR, self.search().json["error"]["status"])
        self.source.error = SourceError(RATE_LIMITED, "HTTP 429", 429)
        self.assertEqual(RATE_LIMITED, self.search().json["error"]["status"])
        asked, self.source.error = self.source.asked, None
        self.assertEqual(RATE_LIMITED, self.search().json["source"]["status"])
        self.assertEqual(asked, self.source.asked)

    def test_usual_needs_two_weeks(self):
        today = now_utc().date()
        days = [{"date": (today - timedelta(days=ago)).isoformat(), "price": 300.0} for ago in range(0, 20)]
        for known, reason, median in ((days[:14], None, None), (days[:15], "BELOW_USUAL", 300.0)):
            one = stay()
            judge(one, known, today)
            self.assertEqual((reason, median), (one["reason"], one["usualPerNight"]))
        poor = stay(reviews=3)
        judge(poor, days, today)
        self.assertIsNone(poor["reason"])

    def test_deals_come_from_the_last_look(self):
        self.scan_tatry()
        deals = self.http.get("/v1/stays/deals").json
        self.assertEqual(["BELOW_SIMILAR"], [deal["reason"] for deal in deals["deals"]])
        self.assertEqual((1, 1, 14), (deals["regions"], deals["daysCollected"], deals["daysNeeded"]))
        self.assertEqual(("tatry", "a0"), (deals["weekends"][0]["area"], deals["weekends"][0]["stay"]["id"]))
        self.remember(300.0, 14)
        self.scan_tatry()
        self.assertEqual("BELOW_USUAL", self.http.get("/v1/stays/deals").json["deals"][0]["reason"])

    def test_every_region_is_looked_at_once_a_day(self):
        now = now_utc()
        steps = 0
        while self.scanner.step(now):
            steps += 1
        self.assertEqual(len(scanned_areas()) * 8, steps)
        self.assertFalse(self.scanner.step(now + timedelta(hours=1)))
        self.assertTrue(self.scanner.step(now + timedelta(hours=21)))

    def test_watched_place_and_region(self):
        self.scan_tatry()
        place = {"id": "p", "kind": "PLACE", "placeId": "a0", "checkIn": FRIDAY.isoformat(), "nights": 2, "adults": 2}
        region = {"id": "r", "kind": "AREA", "area": "tatry", "minRating": 4.0, "nights": 2, "adults": 2}
        wrong = [{"id": "x"}, region | {"id": "y", "area": "mars"}, place | {"id": "z", "placeId": "zzz"}]
        answer = self.http.put("/v1/stays/watches", json={"watches": [place, region, *wrong]}).json
        self.assertEqual((2, [2, 3, 4]), (answer["accepted"], [one["index"] for one in answer["rejected"]]))
        self.assertTrue(self.scanner.step(now_utc()))
        watched = {one["id"]: one for one in self.http.get("/v1/stays/watched").json["watches"]}
        for one in watched.values():
            self.assertEqual((200.0, 1), (one["stay"]["perNight"], len(one["history"])))
        self.http.put("/v1/stays/watches", json={"watches": [region]})
        self.assertEqual(["r"], [one["id"] for one in self.http.get("/v1/stays/watched").json["watches"]])

    def test_answers_have_the_fields_the_app_reads(self):
        self.scan_tatry()
        place = self.http.post("/v1/stays/places/a0", json={"checkIn": FRIDAY.isoformat()}).json
        for name, ours in (("stay_deals", self.http.get("/v1/stays/deals").json), ("stay_place", place),
                           ("stay_search", self.search().json)):  # fmt: skip
            theirs = json.loads(fixture(f"server/{name}.json"))
            self.assertEqual(theirs.keys(), ours.keys(), name)
            for key in ("deals", "stays", "weekends", "offers", "similar", "history"):
                if key in theirs:
                    self.assertEqual(theirs[key][0].keys(), ours[key][0].keys(), f"{name} {key}")
        self.assertEqual(theirs["stays"][0].keys(), stay().keys())

    def test_the_app_has_the_same_areas(self):
        ours = Path(__file__).parents[1] / "radarek/stay_areas.json"
        self.assertEqual(ours.read_bytes(), APP_AREAS.read_bytes())

    def test_poland_has_no_holes(self):
        regions = [area for area in AREAS.values() if area.kind == "REGION"]
        self.assertEqual((20, 12), (len(regions), len(scanned_areas())))
        for city in AREAS.values():
            if city.kind == "CITY":
                middle = (city.box.north + city.box.south) / 2, (city.box.west + city.box.east) / 2
                self.assertEqual(1, sum(middle in region for region in regions), city.id)

    def test_big_regions_are_only_searched(self):
        watch = {"id": "r", "kind": "AREA", "area": "mazowsze", "minRating": 4.0}
        self.assertEqual(0, self.http.put("/v1/stays/watches", json={"watches": [watch]}).json["accepted"])
        big = ["mazowsze", "wielkopolska", "wschod", "dolny-slask", "kujawy"]
        self.stays.look_through([AREAS[id] for id in big], Party(FRIDAY, 2, 2))
        self.assertLessEqual(self.source.asked, MOST_BOXES)

    def test_tiles_cover_the_box(self):
        box = AREAS["mazury"].box
        tiles = box.tiles(BOX_KM)
        self.assertAlmostEqual(
            (box.north - box.south) * (box.east - box.west),
            sum((tile.north - tile.south) * (tile.east - tile.west) for tile in tiles),
        )
        self.assertIn((53.8, 21.57), AREAS["mazury"])
        self.assertNotIn((52.4, 16.9), AREAS["mazury"])

    def test_past_days_are_forgotten(self):
        old = date(2026, 1, 2)
        self.store.record_stays({"a0": 1.0}, old.isoformat(), "2-2", old)
        self.remember(300.0, 1)
        self.store.record_stays({"a0": 2.0}, FRIDAY.isoformat(), "2-2", now_utc().date())
        self.assertEqual({}, self.store.stay_history(["a0"], old.isoformat(), "2-2"))
        self.assertEqual(2, len(self.store.stay_history(["a0"], FRIDAY.isoformat(), "2-2")["a0"]))


class HistoryStaysTest(unittest.TestCase):
    """The answer in tests/data was recorded on 2027-01-01; only addresses were shortened and one country changed."""

    def setUp(self):
        self.sent = []
        self.answer = (Path(__file__).parent / "data/history_stays.json").read_text()

        def http(url, headers, body=None):
            self.sent.append((url, headers, json.loads(body) if body else None))
            return self.answer

        self.source = HistoryStays(StayService("Ceny", "https://prices.example", "key"), http, Rates(lambda: NBP), pause=0)
        self.party = Party(date(2027, 2, 5), 2, 2)

    def test_reads_a_recorded_answer(self):
        found = self.source.in_box(AREAS["tatry"].box, self.party, 60)
        self.assertEqual(1, len(found), "the one abroad is left out")
        one = found[0]
        self.assertEqual(stay().keys(), one.stay.keys())
        lowest = min(offer["amount"] for offer in json.loads(self.answer)["results"][0]["offers"])
        self.assertEqual(round(lowest * 4, 2), one.stay["total"])
        self.assertEqual(one.stay["total"], one.offers[0]["total"])
        url, headers, body = self.sent[0]
        self.assertEqual(("Bearer key", "EUR", {"price_max_eur": 60}), (headers["Authorization"], body["currency"], body["filters"]))

    def test_what_it_does_not_understand_is_an_error(self):
        for answer in ("<html>", "[]", "{}", '{"results": [{"id": "x"}]}'):
            self.answer = answer
            with self.assertRaises(SourceError):
                self.source.in_box(AREAS["tatry"].box, self.party)

    def test_children_under_two_are_counted_apart(self):
        self.answer = json.dumps(json.loads(self.answer)["results"][0])
        self.source.one("prop_5d6c85a2c162693e7449f00b", Party(date(2027, 2, 5), 2, 2, (1, 7)))
        self.assertIn("children=1&infants=1", self.sent[0][0])

    def test_owns_only_its_places(self):
        self.assertTrue(self.source.owns("prop_5d6c85a2c162693e7449f00b"))
        self.assertFalse(self.source.owns("../keys"))


class CompareTest(unittest.TestCase):
    def test_median(self):
        one = stay()
        compare(one, [stay("b", 210.0), stay("c", 250.0), stay("d", 390.0)])
        self.assertEqual((250.0, 3), (one["similarPerNight"], one["similarCount"]))


if __name__ == "__main__":
    unittest.main()
