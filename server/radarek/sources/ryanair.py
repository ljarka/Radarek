"""Ryanair's public fare finder. The twin of RyanairAdapter in the app; keep both in step.

EXPERIMENTAL: built from public descriptions, not confirmed on a live answer yet (docs/SOURCES.md).
"""

import json
import random
import time
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta
from urllib.parse import urlencode

from ..model import BLOCKED, DAYS, NETWORK_ERROR, PARSE_ERROR, RATE_LIMITED, SearchQuery, add_months
from .base import Found, Source, SourceError, make_offer

MAX_NAMED_DESTINATIONS = 3
MAX_ANSWER_BYTES = 10_000_000


def http_get(url: str) -> str:
    request = urllib.request.Request(url, headers={"Accept": "application/json", "User-Agent": "Radarek"})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.read(MAX_ANSWER_BYTES).decode("utf-8", errors="replace")
    except urllib.error.HTTPError as error:
        status = {403: BLOCKED, 429: RATE_LIMITED}.get(error.code, NETWORK_ERROR)
        raise SourceError(status, f"HTTP {error.code}", error.code) from error
    except OSError as error:
        raise SourceError(NETWORK_ERROR, str(error)) from error


class Ryanair(Source):
    id = "ryanair"
    name = "Ryanair"
    airlines = frozenset({"FR"})

    def __init__(self, get=http_get, pause=lambda: time.sleep(random.uniform(1.5, 5))):
        self.get = get
        self.pause = pause

    def collect(self, query: SearchQuery, today: date) -> Found:
        found = Found()
        for index, url in enumerate(request_urls(query, today)):
            if index:
                self.pause()
            try:
                found.offers += parse(self.get(url), query.passengers)
            except SourceError as error:
                found.error = error
                # Refused or changed: asking again would only make it worse.
                if error.status != NETWORK_ERROR:
                    break
        return found


def request_urls(query: SearchQuery, today: date) -> list[str]:
    """One request per origin and month: each answer has only the cheapest trip per destination."""
    first, last = query.depart_range(today)
    months = []
    start = first
    while start <= last:
        next_month = add_months(start.replace(day=1), 1)
        months.append((start, min(last, next_month - timedelta(days=1))))
        start = next_month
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
    parameters = {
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
        "outboundDepartureTimeFrom": "00:00",
        "outboundDepartureTimeTo": "23:59",
        "inboundDepartureTimeFrom": "00:00",
        "inboundDepartureTimeTo": "23:59",
        "adultPaxCount": query.passengers,
        "market": "pl-pl",
        "currency": "PLN",
        "searchMode": "ALL",
    }
    given = {name: value for name, value in parameters.items() if value is not None}
    return "https://www.ryanair.com/api/farfnd/v4/roundTripFares?" + urlencode(given)


def _weekdays(days: frozenset[str]) -> str | None:
    return ",".join(sorted(days, key=DAYS.index)) or None


def parse(body: str, passengers: int) -> list[dict]:
    try:
        return [_offer(fare, passengers) for fare in json.loads(body)["fares"]]
    except (KeyError, TypeError, ValueError) as error:
        raise SourceError(PARSE_ERROR, f"Unknown answer: {type(error).__name__} {error}") from error


def _offer(fare: dict, passengers: int) -> dict:
    out, back = fare["outbound"], fare["inbound"]
    if out["price"]["currencyCode"] != back["price"]["currencyCode"]:
        raise ValueError("different currencies in one fare")
    origin, destination = out["departureAirport"]["iataCode"], out["arrivalAirport"]["iataCode"]
    depart, return_ = (datetime.fromisoformat(leg["departureDate"]) for leg in (out, back))
    price = float(out["price"]["value"]) + float(back["price"]["value"])
    link = booking_url(origin, destination, depart.date(), return_.date(), passengers)
    return make_offer("ryanair", "FR", origin, destination, depart, return_, price, out["price"]["currencyCode"], link)


def booking_url(origin: str, destination: str, depart: date, back: date, passengers: int) -> str:
    return "https://www.ryanair.com/pl/pl/trip/flights/select?" + urlencode(
        {
            "adults": passengers,
            "teens": 0,
            "children": 0,
            "infants": 0,
            "dateOut": depart,
            "dateIn": back,
            "isConnectedFlight": "false",
            "isReturn": "true",
            "originIata": origin,
            "destinationIata": destination,
        }
    )
