"""Ryanair's public fare finder. The twin of RyanairAdapter in the app; keep both in step.

EXPERIMENTAL: built from public descriptions, not confirmed on a live answer yet (docs/SOURCES.md).
"""

import json
import random
import time
from dataclasses import replace
from datetime import date, datetime, timedelta
from urllib.parse import urlencode

from ..far import FAR, only_far
from ..model import DAYS, NETWORK_ERROR, PARSE_ERROR, SearchQuery, add_months, months_between
from ..nearby import near
from .base import Flight, Found, Source, SourceError, http_get, make_offer

MAX_NAMED_DESTINATIONS = 3
MAX_OPEN_JAW_TRIPS = 5


class Ryanair(Source):
    id = "ryanair"
    name = "Ryanair"
    airlines = frozenset({"FR"})

    def __init__(self, get=http_get, pause=lambda: time.sleep(random.uniform(1.5, 5))):
        self.get = get
        self.pause = pause

    def can_search(self, query: SearchQuery) -> bool:
        return super().can_search(query) and not only_far(query.destinations)

    def collect(self, query: SearchQuery, today: date) -> Found:
        found = Found()
        asked = 0

        def ask(url: str, read) -> list:
            """Nothing more is asked after a refusal or a changed answer: it would only make it worse."""
            nonlocal asked
            if found.error and found.error.status != NETWORK_ERROR:
                return []
            if asked:
                self.pause()
            asked += 1
            try:
                return read(self.get(url), query.passengers)
            except SourceError as error:
                found.error = error
                return []

        fares = [fare for url in request_urls(query, today) for fare in ask(url, parse)]
        found.offers = [trip for trip, _ in fares]
        if query.open_jaw:
            found.offers += self._open_jaw_trips(query, today, fares, ask)
        return found

    def _open_jaw_trips(self, query: SearchQuery, today: date, fares: list, ask) -> list[dict]:
        """The cheapest ways there with other ways back: from a neighbouring airport or to another home airport."""
        there = [self.rates.to_pln(way) for trip, way in fares if self._matches_in_pln(query, trip, today)]
        cheapest = {}
        for way in sorted(filter(None, there), key=lambda way: way["price"]):
            cheapest.setdefault(way["destination"], way)
        trips = []
        for way in list(cheapest.values())[:MAX_OPEN_JAW_TRIPS]:
            home = [way["destination"]] if len(query.origins) > 1 else []
            for leave_from in home + near(way["destination"])[:1]:
                for back in ask(way_back_url(query, way, leave_from), parse_one_way):
                    back = self.rates.to_pln(back)
                    usual = back and (back["origin"], back["destination"]) == (way["destination"], way["origin"])
                    if back and not usual and back["destination"] in query.origins:
                        trips.append(_with_way_back(way, back))
        return trips

    def network(self, query: SearchQuery, origin: str, first: date, last: date) -> dict[str, float]:
        """Where one can fly from an airport, with the lowest one-way price. One request."""
        if origin in FAR:
            return {}
        days = {"outboundDepartureDateFrom": first, "outboundDepartureDateTo": last}
        ways = self._ask_alone(_url("oneWayFares", {"departureAirportIataCode": origin, **days}, query), parse_one_way, 1)
        prices = {}
        for way in filter(None, map(self.rates.to_pln, ways)):
            prices[way["destination"]] = min(way["price"], prices.get(way["destination"], way["price"]))
        return prices

    def one_ways(self, origin: str, destination: str, month: date, passengers: int) -> list[Flight]:
        """The cheapest flight of every day of a month. One request."""
        flights = self._ask_alone(per_day_url(origin, destination, month), parse_per_day, (origin, destination, passengers))
        in_pln = []
        for flight, currency in flights:
            price = self.rates.to_pln({"price": flight.price, "currency": currency})
            if price:
                in_pln.append(replace(flight, price=price["price"]))
        return in_pln

    def _ask_alone(self, url: str, read, known) -> list:
        self.pause()
        return read(self.get(url), known)

    def _matches_in_pln(self, query: SearchQuery, trip: dict, today: date) -> bool:
        in_pln = self.rates.to_pln(trip)
        return in_pln is not None and query.matches(in_pln, today)


def _with_way_back(there: dict, back: dict) -> dict:
    return {
        **there,
        "returnDate": back["departDate"],
        "returnTime": back["departTime"],
        "returnFrom": back["origin"] if back["origin"] != there["destination"] else None,
        "returnTo": back["destination"] if back["destination"] != there["origin"] else None,
        "returnBookingUrl": back["bookingUrl"],
        "price": round(there["price"] + back["price"], 2),
        "originalPrice": None,
        "originalCurrency": None,
    }


def way_back_url(query: SearchQuery, there: dict, leave_from: str) -> str:
    shortest, longest = query.trip_length
    depart = date.fromisoformat(there["departDate"])
    return _url(
        "oneWayFares",
        {
            "departureAirportIataCode": leave_from,
            "arrivalAirportIataCode": query.origins[0] if len(query.origins) == 1 else None,
            "outboundDepartureDateFrom": query.exact_return or depart + timedelta(days=shortest),
            "outboundDepartureDateTo": query.exact_return or depart + timedelta(days=longest),
            "outboundDepartureDaysOfWeek": _weekdays(query.return_weekdays),
            **_hours("outbound", query.return_hours),
        },
        query,
    )


def per_day_url(origin: str, destination: str, month: date) -> str:
    return (
        f"https://www.ryanair.com/api/farfnd/v4/oneWayFares/{origin}/{destination}/cheapestPerDay?"
        + urlencode({"outboundMonthOfDate": month.replace(day=1), "market": "pl-pl", "currency": "PLN"})
    )


def request_urls(query: SearchQuery, today: date) -> list[str]:
    """One request per origin and month: each answer has only the cheapest trip per destination."""
    first, last = query.depart_range(today)
    months = [
        (max(first, month), min(last, add_months(month, 1) - timedelta(days=1))) for month in months_between(first, last)
    ]
    named = 1 <= len(query.destinations) <= MAX_NAMED_DESTINATIONS
    destinations = query.destinations if named else (None,)
    return [
        _request_url(query, origin, destination, start, end)
        for origin in query.origins
        for destination in destinations
        for start, end in months
    ]


def _request_url(query: SearchQuery, origin: str, destination: str | None, start: date, end: date) -> str:
    shortest, longest = query.trip_length
    return _url(
        "roundTripFares",
        {
            "departureAirportIataCode": origin,
            "arrivalAirportIataCode": destination,
            "outboundDepartureDateFrom": start,
            "outboundDepartureDateTo": end,
            "inboundDepartureDateFrom": start + timedelta(days=shortest),
            "inboundDepartureDateTo": end + timedelta(days=longest),
            "durationFrom": shortest,
            "durationTo": longest,
            "outboundDepartureDaysOfWeek": _weekdays(query.depart_weekdays),
            "inboundDepartureDaysOfWeek": _weekdays(query.return_weekdays),
            **_hours("outbound", query.depart_hours),
            **_hours("inbound", query.return_hours),
        },
        query,
    )


def _url(what: str, parameters: dict, query: SearchQuery) -> str:
    common = {"adultPaxCount": query.passengers, "market": "pl-pl", "currency": "PLN", "searchMode": "ALL"}
    given = {name: value for name, value in {**parameters, **common}.items() if value is not None}
    return f"https://www.ryanair.com/api/farfnd/v4/{what}?" + urlencode(given)


def _hours(leg: str, hours: tuple[int, int]) -> dict:
    return {f"{leg}DepartureTimeFrom": f"{hours[0]:02}:00", f"{leg}DepartureTimeTo": f"{hours[1] - 1:02}:59"}


def _weekdays(days: frozenset[str]) -> str | None:
    return ",".join(sorted(days, key=DAYS.index)) or None


def parse(body: str, passengers: int) -> list[tuple[dict, dict]]:
    """Each return trip together with its way there alone."""
    return _read(body, lambda fare: _fare(fare, passengers))


def parse_one_way(body: str, passengers: int) -> list[dict]:
    """The answer of `oneWayFares`: the same shape without the way back."""
    return _read(body, lambda fare: _leg(fare["outbound"], passengers))


def parse_per_day(body: str, route: tuple[str, str, int]) -> list[tuple[Flight, str]]:
    """The answer of `cheapestPerDay` with the currency of each price; days without a seat are left out."""
    origin, destination, passengers = route
    try:
        fares = [
            fare for fare in json.loads(body)["outbound"]["fares"]
            if fare["price"] and not fare["soldOut"] and not fare["unavailable"]
        ]
        return [
            (
                Flight(
                    source="ryanair",
                    airline="FR",
                    origin=origin,
                    destination=destination,
                    depart=datetime.fromisoformat(fare["departureDate"]),
                    arrive=datetime.fromisoformat(fare["arrivalDate"]),
                    price=float(fare["price"]["value"]),
                    booking_url=booking_url(
                        origin, destination, datetime.fromisoformat(fare["departureDate"]).date(), None, passengers
                    ),
                ),
                fare["price"]["currencyCode"],
            )
            for fare in fares
        ]
    except (KeyError, TypeError, ValueError) as error:
        raise SourceError(PARSE_ERROR, f"Unknown answer: {type(error).__name__} {error}") from error


def _read(body: str, read) -> list:
    try:
        return [read(fare) for fare in json.loads(body)["fares"]]
    except (KeyError, TypeError, ValueError) as error:
        raise SourceError(PARSE_ERROR, f"Unknown answer: {type(error).__name__} {error}") from error


def _fare(fare: dict, passengers: int) -> tuple[dict, dict]:
    there, inbound = _leg(fare["outbound"], passengers), fare["inbound"]
    if there["currency"] != inbound["price"]["currencyCode"]:
        raise ValueError("different currencies in one fare")
    back = datetime.fromisoformat(inbound["departureDate"])
    trip = {
        **there,
        "returnDate": back.date().isoformat(),
        "returnTime": back.strftime("%H:%M"),
        "price": round(there["price"] + float(inbound["price"]["value"]), 2),
        "bookingUrl": booking_url(
            there["origin"], there["destination"], date.fromisoformat(there["departDate"]), back.date(), passengers
        ),
    }
    return trip, there


def _leg(leg: dict, passengers: int) -> dict:
    origin, destination = leg["departureAirport"]["iataCode"], leg["arrivalAirport"]["iataCode"]
    depart, price = datetime.fromisoformat(leg["departureDate"]), leg["price"]
    link = booking_url(origin, destination, depart.date(), None, passengers)
    return make_offer(
        "ryanair", "FR", origin, destination, depart, None, float(price["value"]), price["currencyCode"], link
    )


def booking_url(origin: str, destination: str, depart: date, back: date | None, passengers: int) -> str:
    return "https://www.ryanair.com/pl/pl/trip/flights/select?" + urlencode(
        {
            "adults": passengers,
            "teens": 0,
            "children": 0,
            "infants": 0,
            "dateOut": depart,
            "dateIn": back or "",
            "isConnectedFlight": "false",
            "isReturn": "true" if back else "false",
            "originIata": origin,
            "destinationIata": destination,
        }
    )
