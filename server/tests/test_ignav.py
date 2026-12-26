import json
import tempfile
import unittest
import unittest.mock
from dataclasses import replace
from datetime import timedelta
from pathlib import Path

from radarek.__main__ import ask_for_ignav
from radarek.api import create_app
from radarek.config import Config
from radarek.model import SearchQuery, now_utc
from radarek.scanner import WARSAW, Scanner
from radarek.sources.base import Found, Source, SourceError, make_offer
from radarek.sources.ignav import Ignav, LimitReached
from radarek.store import Store

TODAY = now_utc().astimezone(WARSAW).date()
OUT, BACK = TODAY + timedelta(days=20), TODAY + timedelta(days=23)


def segment(airline, origin, destination, day, hour="10:00"):
    return {"marketing_carrier_code": airline, "departure_airport": origin, "arrival_airport": destination,
            "departure_time_local": f"{day}T{hour}:00"}


def fare(amount, airline="W6", origin="WAW", destination="BCN", out=OUT, back=BACK, status="verified", via=None, home=None):
    def way(start, end, day, code):
        stops = [start, *([via] if via else []), end]
        return {"segments": [segment(code, a, b, day) for a, b in zip(stops, stops[1:], strict=False)]}

    return {"price": {"amount": amount, "currency": "PLN", "status": status},
            "outbound": way(origin, destination, out, airline), "inbound": way(destination, origin, back, home or airline)}


class Answers:
    """Stands for ignav.com: a list of fares, a calendar, or an error, and what was asked."""

    def __init__(self, *fares, calendar=(), error=None):
        self.fares, self.calendar, self.error, self.asked = list(fares), list(calendar), error, []

    def __call__(self, url, headers, body):
        self.asked.append((url.rsplit("/", 1)[1], headers, body))
        if self.error:
            raise self.error
        if url.endswith("cheapest-dates"):
            return json.dumps({"dates": self.calendar, "observed_at": None})
        return json.dumps({"itineraries": self.fares, "observed_at": "2026-12-26T08:00:00Z"})


class Cached(Source):
    """Stands for Aviasales: old prices of (airline, destination, price)."""

    id = "aviasales"
    name = "Aviasales"
    airlines = frozenset()

    def __init__(self, *trips):
        self.trips = trips

    def collect(self, query, today):
        return Found([cached(*trip) for trip in self.trips])


def cached(airline, destination, price, out=OUT, back=BACK):
    offer = make_offer("aviasales", airline, "WAW", destination, _noon(out), _noon(back), price, "PLN", "https://x")
    return {**offer, "foundOn": str(TODAY - timedelta(days=1))}


def _noon(day):
    return now_utc().replace(tzinfo=None, year=day.year, month=day.month, day=day.day, hour=12, minute=0)


def shown(offers):
    return sorted((offer["sourceId"], offer["airline"], offer["destination"], offer["price"]) for offer in offers)


class IgnavTest(unittest.TestCase):
    query = SearchQuery(origins=("WAW",), months_ahead=2, min_trip_days=2, max_trip_days=7)
    far = replace(query, destinations=("SYD",), direct_only=False, min_trip_days=14, max_trip_days=20)

    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.directory = Path(directory.name)
        self.store = Store(self.directory / "radarek.db")

    def ignav(self, answers, total=100, daily=100, skip=frozenset({"FR"})):
        return Ignav("secret", self.store, total, daily, skip, answers)

    def search(self, answers, *trips, query=None, **limits):
        self.scanner = Scanner(self.store, [Cached(*trips)], 3, live=self.ignav(answers, **limits))
        return self.scanner.search(query or self.query)

    # Confirming

    def test_a_live_price_replaces_the_cached_one_also_when_higher(self):
        found = self.search(Answers(fare(150)), ("W6", "BCN", 99))
        self.assertEqual([("ignav", "W6", "BCN", 150)], shown(found["offers"]))
        self.assertIsNone(found["offers"][0]["foundOn"])
        self.assertIn("wizzair.com", found["offers"][0]["bookingUrl"])
        self.assertEqual("2026-12-26T08:00:00Z", found["offers"][0]["fetchedAt"])
        # The phone never hears about the old price.
        self.assertEqual([("ignav", "W6", "BCN", 150)], shown(self.store.changes(None)["offers"]))
        self.assertEqual(["aviasales", "ignav"], [run["sourceId"] for run in found["runs"]])

    def test_only_the_cheapest_trips_are_asked_about(self):
        answers = Answers()
        self.search(answers, ("W6", "BCN", 99), ("LO", "BCN", 200), ("W6", "BLQ", 50), ("W6", "ATH", 300))
        self.assertEqual(["BLQ", "BCN"], [body["destination"] for _, _, body in answers.asked])

    def test_an_airline_unknown_to_ignav_keeps_its_cached_price(self):
        found = self.search(Answers(fare(150, "LO")), ("W6", "BCN", 99))
        self.assertEqual([("aviasales", "W6", "BCN", 99), ("ignav", "LO", "BCN", 150)], shown(found["offers"]))

    def test_an_answer_is_not_paid_for_twice(self):
        answers = Answers(fare(150, "LO"))
        for _ in range(3):
            found = self.search(answers, ("W6", "BCN", 99))
        self.assertEqual(1, len(answers.asked))
        self.assertEqual(2, len(found["offers"]))

    def test_asks_for_one_adult_in_pln_with_the_key_only_in_the_header(self):
        answers = Answers(fare(150))
        self.search(answers, ("W6", "BCN", 99))
        [(method, headers, body)] = answers.asked
        self.assertEqual(("round-trip", {"X-Api-Key": "secret"}), (method, headers))
        self.assertEqual({"origin": "WAW", "destination": "BCN", "departure_date": str(OUT), "return_date": str(BACK),
                          "adults": 1, "market": "PL", "max_stops": 0}, body)

    def test_only_real_trips_of_one_kind_are_read(self):
        link_only = {"price": {"amount": 0, "currency": "PLN", "status": "unverified"}, "outbound": {"segments": []}}
        fares = (fare(50, status="unverified"), link_only, fare(60, home="LO"), fare(70, via="FRA"), fare(80, "FR"),
                 fare(90, origin="WMI"), fare(120, "W4"), fare(110))
        found = self.search(Answers(*fares), ("W6", "BCN", 99))
        self.assertEqual([("ignav", "W6", "BCN", 110)], shown(found["offers"]))

    def test_the_search_still_decides_about_hours(self):
        found = self.search(Answers(fare(150)), ("W6", "BCN", 99), query=replace(self.query, depart_hours=(11, 24)))
        self.assertEqual([("aviasales", "W6", "BCN", 99)], shown(found["offers"]))

    # Limits and failures

    def test_the_limits_are_hard_and_cached_prices_stay(self):
        for limits in ({"total": 1}, {"daily": 1}):
            with self.subTest(limits):
                self.setUp()
                answers = Answers(fare(150))
                for _ in range(3):
                    found = self.search(answers, ("W6", "BCN", 99), ("W6", "BLQ", 200), **limits)
                self.assertEqual(1, len(answers.asked))
                self.assertEqual((1, 1), self.store.spent("ignav", TODAY))
                self.assertEqual([("aviasales", "W6", "BLQ", 200), ("ignav", "W6", "BCN", 150)], shown(found["offers"]))

    def test_the_daily_limit_starts_again_and_the_total_does_not(self):
        yesterday = TODAY - timedelta(days=1)
        self.assertEqual([True, False], [self.store.spend("ignav", yesterday, 2, 1) for _ in range(2)])
        self.assertTrue(self.store.spend("ignav", TODAY, 2, 1))
        self.assertFalse(self.store.spend("ignav", TODAY + timedelta(days=1), 2, 1))

    def test_a_refusal_makes_it_rest(self):
        answers = Answers(error=SourceError("BLOCKED_403", "HTTP 402 billing_required", 402))
        for _ in range(2):
            found = self.search(answers, ("W6", "BCN", 99))
        self.assertEqual(1, len(answers.asked))
        self.assertEqual([("aviasales", "W6", "BCN", 99)], shown(found["offers"]))
        self.assertEqual("BLOCKED_403", self.store.recent_runs("ignav")[0]["status"])

    def test_no_answer_for_a_route_is_not_a_fault_but_a_changed_answer_is(self):
        self.search(Answers(error=SourceError("NETWORK_ERROR", "HTTP 424", 424)), ("W6", "BCN", 99))
        self.assertEqual("OK", self.store.recent_runs("ignav")[0]["status"])
        self.setUp()
        self.search(Answers({"cost": 1}), ("W6", "BCN", 99))
        self.assertEqual("PARSE_ERROR", self.store.recent_runs("ignav")[0]["status"])

    # Far places

    def test_a_far_place_nobody_knew_is_found_on_its_cheapest_dates(self):
        stay = 17
        day = TODAY + timedelta(days=25)
        days = [{"departure_date": str(day), "price": {"amount": 4000, "currency": "PLN"}},
                {"departure_date": str(day + timedelta(days=1)), "price": None}]
        flight = fare(4100, "QR", destination="SYD", out=day, back=day + timedelta(days=stay), via="DOH")
        answers = Answers(flight, calendar=days)
        for _ in range(2):
            found = self.search(answers, ("W6", "BCN", 99), query=self.far)
        self.assertEqual([("ignav", "QR", "SYD", 4100)], shown(found["offers"]))
        self.assertEqual(1, found["offers"][0]["stops"])
        self.assertIn("google.com/travel/flights", found["offers"][0]["bookingUrl"])
        # Two months are two calendars, then one question about the best dates; the second search costs nothing.
        self.assertEqual(["cheapest-dates", "cheapest-dates", "round-trip"], [method for method, _, _ in answers.asked])
        self.assertEqual(stay, answers.asked[0][2]["stay_days"])
        self.assertNotIn("max_stops", answers.asked[0][2])

    def test_far_places_are_not_looked_for_without_need(self):
        for query in (replace(self.far, direct_only=True), replace(self.far, destinations=()),
                      replace(self.far, destinations=("SYD", "MEL", "PER", "AKL"))):
            answers = Answers()
            self.search(answers, query=query)
            self.assertEqual([], answers.asked)

    # Deals

    def test_a_deal_is_checked_before_the_phone_asks(self):
        for live, deals in ((180, [("ignav", 180)]), (390, [])):
            with self.subTest(live):
                self.setUp()
                for days_ago in range(1, 8):
                    then = now_utc() - timedelta(days=days_ago)
                    self.store.record_route_days([[cached("W6", "BCN", 400)]], then.astimezone(WARSAW).date(), then)
                self.store.set_home(["WAW"])
                answers = Answers(fare(live))
                scanner = Scanner(self.store, [Cached(("W6", "BCN", 150))], 3, live=self.ignav(answers))
                self.assertTrue(scanner.explore_next())
                found = scanner.deals()
                self.assertEqual(deals, [(deal["offer"]["sourceId"], deal["offer"]["price"]) for deal in found["deals"]])
                self.assertEqual([live], [offer["price"] for offer in found["cheapest"]])
                self.assertEqual(1, len(answers.asked))
                # The history stays a history of cached prices, comparable day by day.
                self.assertEqual(150, self.store.route_days("WAW", "BCN", source="aviasales")[-1]["price"])
                self.assertEqual([], self.store.route_days("WAW", "BCN", source="ignav"))

    # Turning it on

    def test_health_says_if_it_is_on(self):
        live = self.ignav(Answers())
        for scanner in (Scanner(self.store, [], 3, live=live), Scanner(self.store, [], 3)):
            http = create_app(self.store, scanner, "key", [live]).test_client()
            [source] = http.get("/v1/health", headers={"Authorization": "Bearer key"}).json["sources"]
            self.assertEqual(("ignav", scanner.live is not None), (source["id"], source["enabled"]))

    def test_a_working_key_is_saved_and_a_wrong_one_is_not(self):
        config = Config.from_env({"RADAREK_DATA": str(self.directory)})
        self.assertEqual((900, 20), (config.ignav_limit, config.ignav_daily))
        for typed, answers, saved in (
            ("wrong key", Answers(), None),
            ("wrong", Answers(error=SourceError("BLOCKED_403", "HTTP 401 invalid_api_key", 401)), None),
            ("good_key-1", Answers(), "good_key-1"),
        ):
            with (
                unittest.mock.patch("getpass.getpass", return_value=typed),
                unittest.mock.patch("radarek.sources.ignav.Ignav", return_value=self.ignav(answers)),
                unittest.mock.patch("builtins.print"),
            ):
                self.assertEqual(saved is None, ask_for_ignav(config) is not None)
            self.assertEqual(saved, config.ignav_key())
        self.assertEqual(0o600, (self.directory / "ignav").stat().st_mode & 0o777)

    def test_limit_reached_is_its_own_error(self):
        with self.assertRaises(LimitReached):
            self.ignav(Answers(), total=0).trips("WAW", "BCN", str(OUT), str(BACK), True)


if __name__ == "__main__":
    unittest.main()
