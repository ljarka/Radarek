"""Joins one-way flights on separate tickets into trips: other airlines there and back, or a change on the way.

Separate tickets mean that nobody waits: after a delay the next flight is lost. So a change takes at least
MIN_CHANGE, always at one airport, and every trip lists its tickets.
"""

import logging
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from zoneinfo import ZoneInfo

from .far import only_far
from .model import SearchQuery, add_months, instant, months_between, now_utc
from .sources.base import Flight, SourceError

log = logging.getLogger("radarek")

ID = "combined"
MIN_CHANGE = timedelta(hours=3)
MAX_CHANGE = timedelta(hours=12)
MAX_ROUTES = 4
MAX_HUBS = 2
MAX_MONTHS = 4
MAX_TRIPS = 20
# Each of them costs a few seconds, and the app waits for the answer.
MAX_SLOW_REQUESTS = 36
# Only the first leg, to an airport with a change, can be a cheap airline then.
MAX_SLOW_REQUESTS_FAR = 12

# Airports with many cheap airlines, where a change makes sense, with the clocks their timetables use.
HUBS = {
    "BGY": "Europe/Rome", "MXP": "Europe/Rome", "CIA": "Europe/Rome", "FCO": "Europe/Rome", "BLQ": "Europe/Rome",
    "PSA": "Europe/Rome", "TSF": "Europe/Rome", "VCE": "Europe/Rome", "NAP": "Europe/Rome", "BRI": "Europe/Rome",
    "CTA": "Europe/Rome", "STN": "Europe/London", "LTN": "Europe/London", "LGW": "Europe/London",
    "MAN": "Europe/London", "EDI": "Europe/London", "BRS": "Europe/London", "DUB": "Europe/Dublin",
    "CRL": "Europe/Brussels", "EIN": "Europe/Amsterdam", "BVA": "Europe/Paris", "MRS": "Europe/Paris",
    "BSL": "Europe/Paris", "CGN": "Europe/Berlin", "NRN": "Europe/Berlin", "HHN": "Europe/Berlin",
    "DTM": "Europe/Berlin", "BER": "Europe/Berlin", "FMM": "Europe/Berlin", "VIE": "Europe/Vienna",
    "BUD": "Europe/Budapest", "PRG": "Europe/Prague", "CPH": "Europe/Copenhagen", "ARN": "Europe/Stockholm",
    "BCN": "Europe/Madrid", "MAD": "Europe/Madrid", "AGP": "Europe/Madrid", "ALC": "Europe/Madrid",
    "PMI": "Europe/Madrid", "VLC": "Europe/Madrid", "OPO": "Europe/Lisbon", "LIS": "Europe/Lisbon",
    "ATH": "Europe/Athens", "SKG": "Europe/Athens", "SOF": "Europe/Sofia", "OTP": "Europe/Bucharest",
    "MLA": "Europe/Malta", "KRK": "Europe/Warsaw", "KTW": "Europe/Warsaw", "WRO": "Europe/Warsaw",
    "GDN": "Europe/Warsaw", "WMI": "Europe/Warsaw", "WAW": "Europe/Warsaw", "POZ": "Europe/Warsaw",
}  # fmt: skip

Way = tuple[Flight, ...]


class Combiner:
    """[ryanair] and [cached] (Travelpayouts) answer about one-way flights; either may be missing."""

    def __init__(self, ryanair=None, cached=None):
        self.sources = {source.id: source for source in (ryanair, cached) if source}
        self.ryanair = ryanair
        self.cached = cached

    def search(self, query: SearchQuery, today: date, known: list[dict], resting: set[str]) -> tuple[list[dict], dict]:
        """Trips cheaper than the [known] ones, and the refusals met on the way by source."""
        work = _Work(self, query, today, resting)
        trips = []
        for origin, destination in _routes(query, known):
            if not work.can_join(origin, destination):
                continue
            there, back = work.ways(origin, destination), work.ways(destination, origin)
            trips += _cheaper(_joined(query, there, back, today), known)
        return trips, work.refusals


class _Work:
    """One search. Remembers the answers, and stops asking a source that has failed."""

    def __init__(self, combiner: Combiner, query: SearchQuery, today: date, resting: set[str]):
        self.query = query
        self.today = today
        self.ryanair = None if "ryanair" in resting else combiner.ryanair
        self.cached = None if "aviasales" in resting else combiner.cached
        self.refusals: dict[str, SourceError] = {}
        self.slow_left = MAX_SLOW_REQUESTS_FAR if only_far(query.destinations) else MAX_SLOW_REQUESTS
        self.answers: dict[tuple, list | dict] = {}
        first, last = query.depart_range(today)
        end = query.exact_return or last + timedelta(days=query.trip_length[1])
        self.first, self.end = first, end
        self.months = months_between(first, end)[:MAX_MONTHS]

    def can_join(self, origin: str, destination: str) -> bool:
        """Without a change it takes a second airline, and only the cached prices have one."""
        ends = ((origin, destination), (destination, origin))
        return self._with_changes or any(self._cached(*route, month) for route in ends for month in self.months)

    @property
    def _with_changes(self) -> bool:
        return not self.query.direct_only and bool(self.query.destinations)

    def ways(self, origin: str, destination: str) -> list[Way]:
        """All known ways from an airport to an airport: direct, and with one change when the search allows it."""
        direct = [(flight,) for flight in self.flights(origin, destination)]
        if not self._with_changes:
            return direct
        changes = []
        for hub in self._hubs(origin, destination):
            changes += _changes(self.flights(origin, hub), self.flights(hub, destination))
        return direct + changes

    def flights(self, origin: str, destination: str) -> list[Flight]:
        found = []
        for month in self.months:
            found += self._cached(origin, destination, month)
            if destination in self._network(origin):
                key = ("ryanair", origin, destination, month)
                found += self._ask("ryanair", key, lambda: self.ryanair.one_ways(origin, destination, month, self.query.passengers))
        return [flight for flight in found if self.first <= flight.depart.date() <= self.end]

    def _cached(self, origin: str, destination: str | None, month: date) -> list[Flight]:
        key = ("aviasales", origin, destination, month)
        return self._ask("aviasales", key, lambda: self.cached.one_ways(origin, destination, month, self.query.passengers, self.today))

    def _network(self, origin: str) -> dict[str, float]:
        """Ryanair's destinations, so that a route it does not fly costs no request."""
        last = min(self.end, add_months(self.first, 2))
        return self._ask("ryanair", ("network", origin), lambda: self.ryanair.network(self.query, origin, self.first, last)) or {}

    def _hubs(self, origin: str, destination: str) -> list[str]:
        """Where flights from both ends meet, the cheapest first. The ways back are taken to go to the same places."""
        ends = [self._reached(origin), self._reached(destination)]
        common = [hub for hub in HUBS if hub in ends[0] and hub in ends[1] and hub not in (origin, destination)]
        return sorted(common, key=lambda hub: ends[0][hub] + ends[1][hub])[:MAX_HUBS]

    def _reached(self, airport: str) -> dict[str, float]:
        prices = dict(self._network(airport))
        for month in self.months:
            for flight in self._cached(airport, None, month):
                prices[flight.destination] = min(flight.price, prices.get(flight.destination, flight.price))
        return prices

    def _ask(self, source_id: str, key: tuple, ask):
        if key in self.answers:
            return self.answers[key]
        slow = source_id == "ryanair"
        source = self.ryanair if slow else self.cached
        if source is None or source_id in self.refusals or (slow and self.slow_left <= 0):
            return []
        self.slow_left -= slow
        try:
            self.answers[key] = ask()
        except SourceError as error:
            log.info("Joining flights stops asking %s: %s", source_id, error)
            self.refusals[source_id] = error
            return []
        return self.answers[key]


def _routes(query: SearchQuery, known: list[dict]) -> list[tuple[str, str]]:
    """The few routes worth the requests: those with the cheapest trips, then the rest of what was asked for."""
    cheapest = [(offer["origin"], offer["destination"]) for offer in sorted(known, key=lambda offer: offer["price"])]
    asked = [(origin, destination) for destination in query.destinations for origin in query.origins]
    routes = [route for route in dict.fromkeys(cheapest + asked) if route[0] != route[1]]
    # A named route without any trip is where joining helps most, so it is not left for the end.
    seen = set(cheapest)
    return sorted(routes, key=lambda route: route in seen)[:MAX_ROUTES] if query.destinations else routes[:MAX_ROUTES]


def _changes(first: list[Flight], second: list[Flight]) -> list[Way]:
    ways = []
    for one in first:
        landed = _landed(one)
        for other in second:
            if landed and MIN_CHANGE <= other.depart - landed <= MAX_CHANGE:
                ways.append((one, other))
    return ways


def _landed(flight: Flight) -> datetime | None:
    """The local time of landing; for a cached price it is known only at the hubs."""
    if flight.arrive or not flight.arrive_utc or flight.destination not in HUBS:
        return flight.arrive
    return flight.arrive_utc.astimezone(ZoneInfo(HUBS[flight.destination])).replace(tzinfo=None)


def _joined(query: SearchQuery, there: list[Way], back: list[Way], today: date) -> list[dict]:
    """For every pair of dates the cheapest trip that fits the search."""
    shortest, longest = query.trip_length
    by_day = defaultdict(list)
    for way in back:
        by_day[way[0].depart.date()].append(way)
    best: dict[tuple, dict] = {}
    for out in there:
        leaves = out[0].depart.date()
        for stay in range(shortest, longest + 1):
            for home in by_day.get(leaves + timedelta(days=stay), []):
                # One airline both ways without a change is an ordinary return flight, found by its own source.
                if len(out) == len(home) == 1 and out[0].airline == home[0].airline:
                    continue
                if home[0].depart - (_landed(out[-1]) or out[-1].depart) < MIN_CHANGE:
                    continue
                offer = _offer(out, home)
                key = (leaves, stay)
                if (key not in best or offer["price"] < best[key]["price"]) and query.matches(offer, today):
                    best[key] = offer
    return list(best.values())


def _cheaper(trips: list[dict], known: list[dict]) -> list[dict]:
    """Two tickets are only worth it when one ticket on the same dates costs more."""
    prices: dict[tuple, float] = {}
    for offer in known:
        key = _dates(offer)
        prices[key] = min(offer["price"], prices.get(key, offer["price"]))
    worth = [trip for trip in trips if trip["price"] < prices.get(_dates(trip), float("inf"))]
    return sorted(worth, key=lambda trip: trip["price"])[:MAX_TRIPS]


def _dates(offer: dict) -> tuple:
    return tuple(offer[name] for name in ("origin", "destination", "departDate", "returnDate"))


def _offer(out: Way, home: Way) -> dict:
    tickets = [*out, *home]
    found = [flight.found_on for flight in tickets if flight.found_on]
    return {
        "sourceId": ID,
        "airline": out[0].airline,
        "origin": out[0].origin,
        "destination": out[-1].destination,
        "departDate": out[0].depart.date().isoformat(),
        "returnDate": home[0].depart.date().isoformat(),
        "departTime": f"{out[0].depart:%H:%M}",
        "returnTime": f"{home[0].depart:%H:%M}",
        "stops": max(len(out), len(home)) - 1,
        "price": round(sum(flight.price for flight in tickets), 2),
        "currency": "PLN",
        "bookingUrl": out[0].booking_url,
        "fetchedAt": instant(now_utc()),
        "originalPrice": None,
        "originalCurrency": None,
        "returnFrom": None,
        "returnTo": None,
        "returnBookingUrl": None,
        "foundOn": min(found).isoformat() if found else None,
        "tickets": [_ticket(flight) for flight in tickets],
    }


def _ticket(flight: Flight) -> dict:
    landed = _landed(flight)
    return {
        "sourceId": flight.source,
        "airline": flight.airline,
        "origin": flight.origin,
        "destination": flight.destination,
        "departAt": f"{flight.depart:%Y-%m-%dT%H:%M:%S}",
        "arriveAt": f"{landed:%Y-%m-%dT%H:%M:%S}" if landed else None,
        "price": round(flight.price, 2),
        "bookingUrl": flight.booking_url,
        "foundOn": flight.found_on.isoformat() if flight.found_on else None,
    }
