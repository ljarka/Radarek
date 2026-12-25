import json
import re
import sys
import unittest
import unittest.mock
from dataclasses import replace
from datetime import date
from pathlib import Path

from radarek.model import SearchQuery, add_months
from radarek.nearby import CLUSTERS
from radarek.rates import Rates
from radarek.sources.base import SourceError
from radarek.sources.ryanair import Ryanair, request_urls
from radarek.sources.wizzair import WizzAir, load_with_browser  # noqa: F401 (import works without Playwright)

from .helpers import fixture

TODAY = date(2026, 12, 31)
QUERY = SearchQuery(origins=("WMI",), months_ahead=1, min_trip_days=3, max_trip_days=3)


def ryanair(*answers):
    """Answers in turn; an exception is raised."""
    waiting = list(answers)
    asked = []

    def get(url):
        asked.append(url)
        answer = waiting.pop(0)
        if isinstance(answer, Exception):
            raise answer
        return answer

    return Ryanair(get, pause=lambda: None), asked


class RyanairTest(unittest.TestCase):
    def test_reads_the_same_fares_as_the_app(self):
        offers, run = ryanair(fixture("ryanair/round_trip_fares.json"))[0].search(QUERY, TODAY)
        self.assertEqual("OK", run["status"])
        self.assertEqual(["BCN", "MLA", "BGY"], [offer["destination"] for offer in offers])
        first = offers[0]
        self.assertEqual(263.5, first["price"])
        self.assertEqual(("2027-01-14", "2027-01-17", "06:35"), (first["departDate"], first["returnDate"], first["departTime"]))
        self.assertIn("originIata=WMI&destinationIata=BCN", first["bookingUrl"])

    def test_keeps_only_what_was_asked_for(self):
        query = replace(QUERY, depart_weekdays=frozenset({"THURSDAY"}))
        offers, _ = ryanair(fixture("ryanair/round_trip_fares.json"))[0].search(query, TODAY)
        self.assertEqual(["BCN"], [offer["destination"] for offer in offers])

    def test_no_fares_is_empty(self):
        _, run = ryanair(fixture("ryanair/empty.json"))[0].search(QUERY, TODAY)
        self.assertEqual("EMPTY", run["status"])

    def test_foreign_prices_are_converted_or_refused(self):
        euro = fixture("ryanair/round_trip_fares.json").replace('"PLN"', '"EUR"')
        source = ryanair(euro, euro)[0]
        source.rates = Rates(lambda: fixture("nbp/table_a.json"))
        first = source.search(QUERY, TODAY)[0][0]
        self.assertEqual((1119.88, "PLN", 263.5, "EUR"), tuple(first[n] for n in ("price", "currency", "originalPrice", "originalCurrency")))
        downloads = []
        source.rates = Rates(lambda: downloads.append(1) or "<html>")
        offers, run = source.search(QUERY, TODAY)
        self.assertEqual(1, len(downloads))
        self.assertEqual(("PARSE_ERROR", []), (run["status"], offers))

    def test_unknown_shape_is_a_parse_error(self):
        for body in (fixture("ryanair/changed_shape.json"), "<html>Access denied</html>", "[]"):
            offers, run = ryanair(body)[0].search(QUERY, TODAY)
            self.assertEqual(("PARSE_ERROR", []), (run["status"], offers))

    def test_refusal_stops_at_once_and_network_error_does_not(self):
        source, asked = ryanair(SourceError("BLOCKED_403", "HTTP 403", 403))
        _, run = source.search(replace(QUERY, months_ahead=4), TODAY)
        self.assertEqual(("BLOCKED_403", 403, 1), (run["status"], run["httpCode"], len(asked)))
        source, asked = ryanair(SourceError("NETWORK_ERROR", "timeout"), fixture("ryanair/round_trip_fares.json"))
        offers, run = source.search(replace(QUERY, months_ahead=2), TODAY)
        self.assertEqual(("NETWORK_ERROR", 3, 2), (run["status"], len(offers), len(asked)))

    def test_asks_per_month_and_names_only_a_few_destinations(self):
        named = request_urls(replace(QUERY, origins=("WMI", "WAW"), destinations=("BCN", "AGP"), months_ahead=2), TODAY)
        self.assertEqual(2 * 2 * 2, len(named))
        self.assertIn("outboundDepartureDateFrom=2027-01-01&outboundDepartureDateTo=2027-01-31", named[0])
        many = request_urls(replace(QUERY, destinations=("BCN", "AGP", "ALC", "PMI")), TODAY)
        self.assertEqual(1, len(many))
        self.assertNotIn("arrivalAirportIataCode", many[0])

    def test_finds_another_way_back_for_the_cheapest_trips(self):
        answers = [fixture("ryanair/round_trip_fares.json"), fixture("ryanair/one_way_fares.json")]
        source, asked = ryanair(*answers)
        offers, run = source.search(replace(QUERY, destinations=("BCN",), open_jaw=True), TODAY)
        self.assertEqual("OK", run["status"])
        (trip,) = [offer for offer in offers if offer["returnFrom"]]
        self.assertEqual(("GRO", None, 199.0, "21:10"), tuple(trip[n] for n in ("returnFrom", "returnTo", "price", "returnTime")))
        self.assertIn("isReturn=false", trip["bookingUrl"])
        self.assertIn("originIata=GRO", trip["returnBookingUrl"])
        self.assertIn("/oneWayFares?departureAirportIataCode=GRO&arrivalAirportIataCode=WMI", asked[1])
        self.assertIn("outboundDepartureDateFrom=2027-01-17", asked[1])

    def test_asks_and_filters_by_hours(self):
        evening = replace(QUERY, depart_hours=(16, 24))
        self.assertIn("outboundDepartureTimeFrom=16%3A00&outboundDepartureTimeTo=23%3A59", request_urls(evening, TODAY)[0])
        offers, _ = ryanair(fixture("ryanair/round_trip_fares.json"))[0].search(evening, TODAY)
        self.assertNotIn("BCN", [offer["destination"] for offer in offers])

    def test_neighbouring_airports_are_the_same_as_in_the_app(self):
        path = "core/model/src/main/kotlin/com/github/ljarka/radarek/core/model/Nearby.kt"
        app = re.findall(r'"([A-Z]{3}(?: [A-Z]{3})+)"', (Path(__file__).parents[2] / path).read_text())
        self.assertEqual([line.split() for line in app], CLUSTERS)

    def test_months_end_like_in_java(self):
        self.assertEqual(date(2027, 2, 28), add_months(date(2026, 12, 31), 2))
        self.assertEqual(date(2027, 12, 31), add_months(date(2026, 12, 31), 12))


def wizz_answer():
    def flight(at, price, club):
        fares = [(price, False), (club, True)]
        return {
            "departureDateTime": at,
            "fares": [{"wdc": wdc, "basePrice": {"amount": amount, "currencyCode": "PLN"}} for amount, wdc in fares],
        }

    return json.dumps(
        {
            "outboundFlights": [flight("2027-01-14T06:10:00", 129.0, 89.0), flight("2027-01-14T18:00:00", 199.0, 150.0)],
            "returnFlights": [flight("2027-01-17T21:00:00", 119.0, 79.0)],
        }
    )


class WizzAirTest(unittest.TestCase):
    exact = replace(
        QUERY, origins=("WAW",), destinations=("BCN",), exact_depart=date(2027, 1, 14), exact_return=date(2027, 1, 17)
    )

    def test_adds_the_cheapest_way_there_and_back_without_club_prices(self):
        offers, run = WizzAir(lambda url: wizz_answer()).search(self.exact, TODAY)
        self.assertEqual("OK", run["status"])
        self.assertEqual([(248.0, "06:10", "21:00")], [(o["price"], o["departTime"], o["returnTime"]) for o in offers])

    def test_unknown_shape_is_a_parse_error(self):
        for body in ("{}", "<html>", '{"outboundFlights": [{}], "returnFlights": []}'):
            self.assertEqual("PARSE_ERROR", WizzAir(lambda url: body).search(self.exact, TODAY)[1]["status"])

    def test_missing_browser_is_a_failed_run(self):
        with unittest.mock.patch.dict(sys.modules, {"playwright.sync_api": None}):
            _, run = WizzAir().search(self.exact, TODAY)
        self.assertEqual("NETWORK_ERROR", run["status"])
        self.assertIn("RADAREK_IMAGE=browser", run["errorMessage"])

    def test_searches_only_exact_trips(self):
        self.assertTrue(WizzAir().can_search(self.exact))
        self.assertFalse(WizzAir().can_search(replace(self.exact, exact_depart=None)))
        self.assertFalse(WizzAir().can_search(replace(self.exact, destinations=())))
        self.assertFalse(WizzAir().can_search(replace(self.exact, airlines=frozenset({"FR"}))))
