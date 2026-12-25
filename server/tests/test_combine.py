import tempfile
import unittest
from dataclasses import replace
from datetime import date, datetime, timedelta, timezone
from pathlib import Path

from radarek.combine import Combiner
from radarek.model import SearchQuery, now_utc
from radarek.scanner import Scanner
from radarek.sources.base import Flight, SourceError
from radarek.sources.ryanair import Ryanair
from radarek.sources.travelpayouts import Travelpayouts
from radarek.store import Store

from .helpers import fixture

TODAY = date(2026, 12, 25)
QUERY = SearchQuery(
    origins=("POZ",), destinations=("TIA",), exact_depart=date(2027, 1, 14), exact_return=date(2027, 1, 17),
    separate_tickets=True,
)  # fmt: skip


def flight(route, at, price, airline="FR", hours=2, **more):
    origin, destination = route.split("-")
    depart = datetime.fromisoformat(f"2027-01-{at}")
    source = "ryanair" if airline == "FR" else "aviasales"
    return Flight(source, airline, origin, destination, depart, price, f"https://x/{route}", depart + timedelta(hours=hours), **more)


class Flights:
    """Knows some flights; stands for either source."""

    def __init__(self, source_id, *flights):
        self.id = source_id
        self.flights = flights
        self.asked = []
        self.error = None

    def network(self, query, origin, first, last):
        self._ask(origin)
        return {flight.destination: flight.price for flight in self.flights if flight.origin == origin}

    def one_ways(self, origin, destination, month, passengers, today=None):
        self._ask((origin, destination))
        return [f for f in self.flights if f.origin == origin and destination in (None, f.destination)]

    def _ask(self, what):
        self.asked.append(what)
        if self.error:
            raise self.error


def combine(ryanair, cached, query=QUERY, known=(), resting=frozenset()):
    return Combiner(ryanair, cached).search(query, TODAY, list(known), set(resting))


class TwoAirlinesTest(unittest.TestCase):
    ryanair = Flights("ryanair", flight("POZ-TIA", "14T06:00", 60), flight("TIA-POZ", "17T10:00", 150))

    def wizz(self, price=80, at="17T20:00"):
        return Flights("aviasales", flight("TIA-POZ", at, price, "W6", found_on=date(2026, 12, 23)))

    def test_there_with_one_airline_and_back_with_another(self):
        [trip], refusals = combine(self.ryanair, self.wizz())
        self.assertEqual({}, refusals)
        self.assertEqual((140, 0, "2026-12-23"), (trip["price"], trip["stops"], trip["foundOn"]))
        self.assertEqual(
            [("ryanair", "FR", "POZ", "TIA"), ("aviasales", "W6", "TIA", "POZ")],
            [tuple(ticket[n] for n in ("sourceId", "airline", "origin", "destination")) for ticket in trip["tickets"]],
        )

    def test_only_when_one_ticket_costs_more(self):
        [trip], _ = combine(self.ryanair, self.wizz())
        self.assertEqual([], combine(self.ryanair, self.wizz(), known=[{**trip, "price": 139}])[0])
        self.assertEqual(1, len(combine(self.ryanair, self.wizz(), known=[{**trip, "price": 141}])[0]))

    def test_keeps_to_the_dates_and_chosen_airlines(self):
        self.assertEqual([], combine(self.ryanair, self.wizz(at="18T20:00"))[0])
        for airlines, found in (({"W6"}, 0), ({"W6", "FR"}, 1)):
            query = replace(QUERY, airlines=frozenset(airlines))
            self.assertEqual(found, len(combine(self.ryanair, self.wizz(), query)[0]))

    def test_ryanair_is_not_asked_when_there_is_nothing_to_join(self):
        ryanair = Flights("ryanair", *self.ryanair.flights)
        self.assertEqual([], combine(ryanair, Flights("aviasales"))[0])
        self.assertEqual([], ryanair.asked)


class ChangeTest(unittest.TestCase):
    query = replace(QUERY, direct_only=False)

    def flights(self, second="14T11:00"):
        return Flights(
            "ryanair",
            flight("POZ-BGY", "14T06:00", 50), flight("BGY-TIA", second, 40),
            flight("TIA-BGY", "17T06:00", 45), flight("BGY-POZ", "17T13:00", 55),
        )  # fmt: skip

    def test_changes_at_an_airport_both_ends_reach(self):
        [trip], _ = combine(self.flights(), None, self.query)
        self.assertEqual((190, 1, 4), (trip["price"], trip["stops"], len(trip["tickets"])))
        self.assertEqual("2027-01-14T08:00:00", trip["tickets"][0]["arriveAt"])

    def test_a_change_takes_three_to_twelve_hours(self):
        # Landing is at 8:00.
        for second, found in (("14T10:59", 0), ("14T11:00", 1), ("14T20:00", 1), ("14T20:01", 0), ("14T07:00", 0)):
            self.assertEqual(found, len(combine(self.flights(second), None, self.query)[0]), second)

    def test_no_change_when_only_direct_flights_are_wanted(self):
        self.assertEqual([], combine(self.flights(), None)[0])

    def test_clocks_of_two_countries(self):
        # 6:00 in Poznań and two and a half hours in the air is 7:30 in Stansted.
        cached = flight("POZ-STN", "14T06:00", 50, "W6")
        cached = replace(cached, arrive=None, arrive_utc=datetime(2027, 1, 14, 7, 30, tzinfo=timezone.utc))
        ryanair = Flights(
            "ryanair", flight("STN-TIA", "14T10:30", 40), flight("TIA-STN", "17T06:00", 45), flight("STN-POZ", "17T13:00", 55)
        )
        [trip], _ = combine(ryanair, Flights("aviasales", cached), self.query)
        self.assertEqual("2027-01-14T07:30:00", trip["tickets"][0]["arriveAt"])


class RefusalTest(unittest.TestCase):
    def test_a_refusal_stops_the_source_and_makes_it_rest(self):
        ryanair = Flights("ryanair", *TwoAirlinesTest.ryanair.flights)
        ryanair.error = SourceError("BLOCKED_403", "HTTP 403", 403)
        wizz = TwoAirlinesTest().wizz()
        with tempfile.TemporaryDirectory() as directory:
            store = Store(Path(directory) / "radarek.db")
            scanner = Scanner(store, [], 3, Combiner(ryanair, wizz))
            soon = now_utc().date() + timedelta(days=30)
            query = replace(QUERY, exact_depart=soon, exact_return=soon + timedelta(days=3), direct_only=False)
            self.assertEqual([], scanner.search(query)["offers"])
            self.assertEqual(1, len(ryanair.asked))
            self.assertEqual("BLOCKED_403", store.recent_runs("ryanair")[0]["status"])
        ryanair.asked.clear()
        combine(ryanair, wizz, resting={"ryanair"})
        self.assertEqual([], ryanair.asked)


class SourcesTest(unittest.TestCase):
    def test_ryanair_gives_the_cheapest_flight_of_each_day(self):
        asked = []
        source = Ryanair(lambda url: asked.append(url) or fixture("ryanair/cheapest_per_day.json"), pause=lambda: None)
        [found] = source.one_ways("POZ", "STN", date(2027, 1, 1), 2)
        self.assertEqual((60, datetime(2027, 1, 14, 6), datetime(2027, 1, 14, 8, 30)), (found.price, found.depart, found.arrive))
        self.assertIn("/oneWayFares/POZ/STN/cheapestPerDay?outboundMonthOfDate=2027-01-01", asked[0])
        self.assertIn("adults=2", found.booking_url)
        with self.assertRaises(SourceError):
            Ryanair(lambda url: "{}", pause=lambda: None).one_ways("POZ", "STN", date(2027, 1, 1), 1)

    def test_ryanair_network_has_the_lowest_prices(self):
        source = Ryanair(lambda url: fixture("ryanair/one_way_fares.json"), pause=lambda: None)
        self.assertEqual(80, source.network(QUERY, "GRO", TODAY, TODAY)["WMI"])

    def test_cached_flights_know_when_they_land(self):
        source = Travelpayouts("t", get=lambda url, headers: fixture("aviasales/one_way.json"), pause=lambda: None)
        [found] = source.one_ways("LTN", None, date(2027, 1, 1), 1, TODAY)
        self.assertEqual(datetime(2027, 1, 17, 21, tzinfo=timezone.utc), found.arrive_utc)
        self.assertEqual((90, date(2026, 12, 24)), (found.price, found.found_on))
        self.assertIn("/LTN/WMI/2027-01-17/null/1/", found.booking_url)


if __name__ == "__main__":
    unittest.main()
