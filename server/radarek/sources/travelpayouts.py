"""Prices that Aviasales users have seen, from the official Travelpayouts Data API. Needs the owner's free token.

Covers many airlines, but nothing here is live: a price is up to a few days old and has to be checked before buying.
EXPERIMENTAL: the owner saw real answers, nobody compared the prices with the airlines yet (docs/SOURCES.md).
Documentation: https://support.travelpayouts.com/hc/en-us/articles/203956163
"""

import json
import re
import time
from datetime import date, datetime, timedelta, timezone
from itertools import islice, product
from urllib.parse import urlencode

from ..far import only_far
from ..model import BLOCKED, NETWORK_ERROR, PARSE_ERROR, SearchQuery, months_between
from .base import Flight, Found, Source, SourceError, http_get, make_offer
from .wizzair import booking_url as wizzair_url

API = "https://api.travelpayouts.com/aviasales/v3/prices_for_dates?"
PAGE = "https://www.aviasales.com"
MAX_NAMED_DESTINATIONS = 3
# Asking for each destination by its name takes a request per airport and month; the app waits for the answer.
MAX_NAMED_REQUESTS = 120
MAX_FAILURES = 3
# Airports of one city: the API answers for the whole city, so one of them is enough in the long list of questions.
SAME_CITY = {"WMI": "WAW", "HND": "NRT", "ITM": "KIX"}

# One brand flies under several codes, and the app filters and counts baggage by brand.
BRANDS = {"W4": "W6", "W9": "W6", "5W": "W6", "D8": "DY", "EC": "U2", "DS": "U2", "TO": "HV"}
RYANAIR_GROUP = frozenset({"FR", "RR", "RK", "MW"})
SEARCH_DATE = re.compile(r"[?&]search_date=(\d{8})(?:&|$)")


class Travelpayouts(Source):
    id = "aviasales"
    name = "Aviasales"
    airlines = frozenset()

    def __init__(self, token: str, skip: frozenset[str] = frozenset(), get=http_get, pause=lambda: time.sleep(0.3)):
        """[skip] are airlines that another source reads live: an old price must not hide a fresh one."""
        self.token = token
        self.skip = skip
        self.get = get
        self.pause = pause

    def collect(self, query: SearchQuery, today: date) -> Found:
        found = Found()
        first, last = query.depart_range(today)
        days = [first] if query.exact_depart else [f"{month:%Y-%m}" for month in months_between(first, last)]
        named = 1 <= len(query.destinations) <= MAX_NAMED_DESTINATIONS
        cheapest = {}
        places = query.destinations if named else (None,)
        by_name = not named and bool(query.destinations) and not query.direct_only
        # The answer about "anywhere" ends at the 1000 cheapest trips, and none of them goes to Australia.
        pointless = by_name and only_far(query.destinations)
        refused = not pointless and self._gather(query, today, product(query.origins, places, days), cheapest, found)
        if not refused and not found.error and by_name:
            reached = {trip["destination"] for trip in cheapest.values() if query.matches(trip, today)}
            missing = [place for place in query.destinations if place not in reached and SAME_CITY.get(place) not in query.destinations]
            origins = [origin for origin in query.origins if SAME_CITY.get(origin) not in query.origins]
            questions = ((origin, place, day) for place, origin, day in product(missing, origins, days))
            self._gather(query, today, islice(questions, MAX_NAMED_REQUESTS), cheapest, found)
        found.offers = list(cheapest.values())
        return found

    def _gather(self, query: SearchQuery, today: date, questions, cheapest: dict, found: Found) -> bool:
        """Adds the answers to [cheapest]. True when the source has refused and must be left alone."""
        failures = 0
        for origin, destination, day in questions:
            try:
                rows = self._ask(origin, destination, day, query.direct_only, query.exact_return, one_way=False)
                trips = _read_all(rows, lambda row: _trip(row, query.passengers, today))
            except SourceError as error:
                found.error = error
                failures += 1
                if error.status != NETWORK_ERROR or failures >= MAX_FAILURES:
                    return True
                continue
            for trip in trips:
                # The app knows a trip by its airline and dates, so of several hours only the cheapest counts.
                key = tuple(trip[name] for name in ("airline", "origin", "destination", "departDate", "returnDate"))
                if trip["airline"] in self.skip:
                    continue
                if key not in cheapest or trip["price"] < cheapest[key]["price"]:
                    cheapest[key] = trip
        return False

    def one_ways(self, origin: str, destination: str | None, month: date, passengers: int, today: date) -> list[Flight]:
        """Direct flights in a month; [destination] None means anywhere."""
        rows = self._ask(origin, destination, f"{month:%Y-%m}", True, None, one_way=True)
        flights = _read_all(rows, lambda row: _flight(row, passengers, today))
        return [flight for flight in flights if flight.airline not in self.skip]

    def _ask(self, origin, destination, day, direct: bool, back: date | None, one_way: bool) -> list[dict]:
        given = {
            "origin": origin,
            "destination": destination,
            "departure_at": day,
            "return_at": back,
            "one_way": str(one_way).lower(),
            "direct": str(direct).lower(),
            "market": "pl",
            "currency": "pln",
            "sorting": "price",
            "limit": 1000,
        }
        self.pause()
        url = API + urlencode({name: value for name, value in given.items() if value is not None})
        try:
            body = self.get(url, {"X-Access-Token": self.token})
        except SourceError as error:
            if error.http_code == 401:
                raise SourceError(BLOCKED, "Travelpayouts odrzucił token", 401) from error
            raise
        return _rows(body)


def _rows(body: str) -> list[dict]:
    try:
        answer = json.loads(body)
        if answer["success"] is not True or answer.get("currency", "pln").lower() != "pln":
            raise ValueError(answer.get("error") or "not the answer that was asked for")
        rows = answer["data"]
        if not isinstance(rows, list):
            raise TypeError("data is not a list")
        return rows
    except (AttributeError, KeyError, TypeError, ValueError) as error:
        raise SourceError(PARSE_ERROR, f"Unknown answer: {type(error).__name__} {error}") from error


def _read_all(rows: list[dict], read) -> list:
    """Users' searches bring an odd row now and then; when no row can be read, the answer has changed."""
    good, problem = [], None
    for row in rows:
        try:
            good.append(read(row))
        except (AttributeError, KeyError, TypeError, ValueError) as error:
            problem = error
    if problem and not good:
        raise SourceError(PARSE_ERROR, f"Unknown answer: {type(problem).__name__} {problem}")
    return good


def _trip(row: dict, passengers: int, today: date) -> dict:
    depart, back = datetime.fromisoformat(row["departure_at"]), datetime.fromisoformat(row["return_at"])
    airline, origin, destination = _airline(row), row["origin_airport"], row["destination_airport"]
    link = _link(row, airline, origin, destination, depart, back, passengers)
    offer = make_offer("aviasales", airline, origin, destination, depart, back, _price(row), "PLN", link)
    offer["stops"] = max(int(row["transfers"]), int(row["return_transfers"]))
    found_on = _found_on(row, today)
    offer["foundOn"] = found_on.isoformat() if found_on else None
    return offer


def _flight(row: dict, passengers: int, today: date) -> Flight:
    depart = datetime.fromisoformat(row["departure_at"])
    airline, origin, destination = _airline(row), row["origin_airport"], row["destination_airport"]
    if int(row["transfers"]) != 0:
        raise ValueError("not a direct flight")
    minutes = row.get("duration_to") or row.get("duration")
    return Flight(
        source="aviasales",
        airline=airline,
        origin=origin,
        destination=destination,
        depart=depart.replace(tzinfo=None),
        arrive_utc=(depart + timedelta(minutes=int(minutes))).astimezone(timezone.utc) if minutes and depart.tzinfo else None,
        price=_price(row),
        booking_url=_link(row, airline, origin, destination, depart, None, passengers),
        found_on=_found_on(row, today),
    )


def _price(row: dict) -> float:
    price = float(row["price"])
    if price <= 0:
        raise ValueError("no price")
    return price


def _airline(row: dict) -> str:
    code = row["airline"]
    if not re.fullmatch(r"[A-Z0-9]{2}", code):
        raise ValueError("wrong airline")
    return BRANDS.get(code, code)


def _link(row, airline, origin, destination, depart, back, passengers) -> str:
    """The airline's own page when its address is known, otherwise the ticket on Aviasales."""
    if airline == "W6":
        return wizzair_url(origin, destination, depart.date(), back.date() if back else None, passengers)
    if not row["link"].startswith("/search/"):
        raise ValueError("wrong link")
    return PAGE + row["link"]


def _found_on(row: dict, today: date) -> date | None:
    """The day of the search that saw this price, a part of the link; None when it is not there or makes no sense."""
    written = SEARCH_DATE.search(row["link"])
    try:
        day = datetime.strptime(written[1], "%d%m%Y").date() if written else None
    except ValueError:
        return None
    # A day ahead happens around midnight, because the search has its own time zone.
    return min(day, today) if day and today - timedelta(days=30) <= day <= today + timedelta(days=1) else None
