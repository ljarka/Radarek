"""Live prices of many airlines from the official Ignav API. Needs the owner's key.

Every request counts: 1000 are free once, the rest costs money. So this source never searches widely. It checks the
best prices that others have found, and fills in far places that nobody else knew. The limits are kept in the store.
EXPERIMENTAL: the owner saw real answers, nobody compared the prices with the airlines yet (docs/SOURCES.md).
Documentation: https://ignav.com/docs
"""

import json
import urllib.error
import urllib.request
from datetime import date, datetime, timedelta
from itertools import islice, product
from urllib.parse import urlencode
from zoneinfo import ZoneInfo

from ..model import BLOCKED, DAYS, NETWORK_ERROR, PARSE_ERROR, RATE_LIMITED, SearchQuery, now_utc
from .base import MAX_ANSWER_BYTES, SourceError, make_offer
from .travelpayouts import BRANDS, SAME_CITY, _read_all
from .wizzair import booking_url as wizzair_url

API = "https://ignav.com/api/fares/"
WARSAW = ZoneInfo("Europe/Warsaw")
CACHED = "aviasales"
# An answer is used again for this long: a price that stays the same costs two requests a day, not eight.
VALID = timedelta(hours=12)
CALENDAR_VALID = timedelta(hours=24)
CALENDAR_DAYS = 31
CALENDAR_LAST = 329
MAX_CONFIRMED = 2
MAX_CALENDARS = 6
MAX_FAR_TRIPS = 2
MAX_FAR_DESTINATIONS = 3
MAX_AIRLINES = 5


class LimitReached(Exception):
    """The owner's limit, not a fault of the source."""


def http_post(url: str, headers: dict[str, str], body: dict) -> str:
    request = urllib.request.Request(
        url,
        data=json.dumps(body).encode(),
        headers={"Accept": "application/json", "Content-Type": "application/json", "User-Agent": "Radarek", **headers},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            return response.read(MAX_ANSWER_BYTES).decode("utf-8", errors="replace")
    except urllib.error.HTTPError as error:
        # 402 is an unpaid account and 429 the spending limit set at Ignav: both need the owner, so the source rests.
        status = {401: BLOCKED, 402: BLOCKED, 403: BLOCKED, 429: RATE_LIMITED}.get(error.code, NETWORK_ERROR)
        raise SourceError(status, f"HTTP {error.code} {_code(error)}".strip(), error.code) from error
    except OSError as error:
        raise SourceError(NETWORK_ERROR, str(error)) from error


def _code(error: urllib.error.HTTPError) -> str:
    try:
        return str(json.loads(error.read(10_000))["error"]["code"])[:60]
    except (OSError, ValueError, KeyError, TypeError):
        return ""


class Ignav:
    id = "ignav"
    name = "Ignav"
    trust = "EXPERIMENTAL"

    def __init__(self, key: str, store, total: int, daily: int, skip: frozenset[str] = frozenset(), post=http_post):
        """[total] and [daily] are the most requests ever and in one day; [skip] are airlines read live elsewhere."""
        self.key = key
        self.store = store
        self.total = total
        self.daily = daily
        self.skip = skip
        self.post = post

    # What the server uses it for

    def confirm(self, offers: list[dict], direct: bool, fits=lambda trip: True, limit: int = MAX_CONFIRMED) -> list[dict]:
        """[offers] with live prices in place of the cached ones that would be announced first.

        A phone announces the cheapest trip to each destination, so only those are asked about. When the price has
        gone up, the next cheapest takes its place and is checked too, until [limit] questions.
        """
        offers = self.settle(offers, direct, fits)
        for _ in range(limit):
            leaders = {}
            for offer in sorted(offers, key=lambda offer: offer["price"]):
                leaders.setdefault(offer["destination"], offer)
            doubtful = next((offer for offer in leaders.values() if self.is_doubtful(offer, direct)), None)
            if doubtful is None:
                break
            offers = _replace(offers, _best(self.trips(*_dates(doubtful), direct), fits))
        return offers

    def settle(self, offers: list[dict], direct: bool, fits=lambda trip: True) -> list[dict]:
        """[offers] with the live prices that are already known. Costs nothing."""
        trips = dict.fromkeys(_dates(offer) for offer in offers if _is_cached(offer))
        known = self.store.kept_answers([_trip_key(*trip, direct) for trip in trips], now_utc() - VALID)
        for live in known:
            offers = _replace(offers, _best(live, fits))
        return offers

    def is_doubtful(self, offer: dict, direct: bool) -> bool:
        """A cached price that was not asked about lately."""
        return _is_cached(offer) and self._known(_trip_key(*_dates(offer), direct), VALID) is None

    def check(self, offer: dict, direct: bool) -> None:
        """Asks about one trip, so that [settle] knows it."""
        self.trips(*_dates(offer), direct)

    def find_far(self, query: SearchQuery, today: date, offers: list[dict]) -> list[dict]:
        """Trips to the few named places that no other source has reached. Only for searches that allow changes."""
        if query.direct_only or not 1 <= len(query.destinations) <= MAX_FAR_DESTINATIONS:
            return []
        reached = {offer["destination"] for offer in offers}
        missing = [place for place in query.destinations if place not in reached]
        origins = [origin for origin in query.origins if SAME_CITY.get(origin) not in query.origins]
        routes = [route for route in product(origins, missing) if route[0] != route[1]]
        found = []
        for origin, destination, depart, back in self._cheapest_dates(query, today, routes):
            trips = self.trips(origin, destination, depart, back, direct=False)
            found += _best(trips, lambda trip: query.matches(trip, today))
        return found

    def trips(self, origin: str, destination: str, depart: str, back: str, direct: bool) -> list[dict]:
        """All live trips on these dates, the cheapest first."""
        key = _trip_key(origin, destination, depart, back, direct)
        known = self._known(key, VALID)
        if known is not None:
            return known
        asked = {"origin": origin, "destination": destination, "departure_date": depart, "return_date": back}
        answer = self._ask("round-trip", asked, direct)
        fares = [fare for fare in _list(answer, "itineraries") if _is_real(fare)]
        trips = [
            trip
            for trip in _read_all(fares, lambda fare: _trip(fare, answer))
            if trip
            and _dates(trip) == (origin, destination, depart, back)
            and trip["airline"] not in self.skip
            and (trip["stops"] == 0 or not direct)
        ]
        trips.sort(key=lambda trip: trip["price"])
        self.store.keep_answer(key, trips, now_utc())
        return trips

    def ask_anything(self, depart: date, back: date) -> None:
        """One request that shows if the key works."""
        dates = {"departure_date": str(depart), "return_date": str(back)}
        self._ask("round-trip", {"origin": "WAW", "destination": "LHR", **dates}, direct=True)

    # Dates of far trips

    def _cheapest_dates(self, query: SearchQuery, today: date, routes: list[tuple]) -> list[tuple]:
        if query.exact_depart and query.exact_return:
            dates = str(query.exact_depart), str(query.exact_return)
            return [(*route, *dates) for route in routes[:MAX_FAR_TRIPS]]
        stay = _stay(query)
        if stay is None:
            return []
        first, last = query.depart_range(today)
        last = min(last, today + timedelta(days=CALENDAR_LAST))
        starts = [first + timedelta(days=days) for days in range(0, (last - first).days + 1, CALENDAR_DAYS)]
        priced = []
        for start, route in islice(product(starts, routes), MAX_CALENDARS):
            end = min(start + timedelta(days=CALENDAR_DAYS - 1), last)
            for day, price in self._calendar(*route, start, end, stay):
                depart = date.fromisoformat(day)
                if not first <= depart <= last:
                    continue
                if not query.depart_weekdays or DAYS[depart.weekday()] in query.depart_weekdays:
                    priced.append((price, *route, day, str(depart + timedelta(days=stay))))
        # The calendar does not name the airline and calls its prices unverified, so it only chooses the dates.
        return [trip[1:] for trip in sorted(set(priced))[:MAX_FAR_TRIPS]]

    def _calendar(self, origin: str, destination: str, start: date, end: date, stay: int) -> list[list]:
        # The window moves every day, and the answer of yesterday would otherwise never fit.
        key = f"calendar|{origin}|{destination}|{start:%Y-%m}|{(start.day - 1) // 16}|{(end - start).days}|{stay}"
        known = self._known(key, CALENDAR_VALID)
        if known is not None:
            return known
        dates = {"start": str(start), "end": str(end)}
        asked = {"origin": origin, "destination": destination, "departure_date_range": dates, "stay_days": stay}
        days = [day for day in _list(self._ask("cheapest-dates", asked, direct=False), "dates") if day.get("price")]
        prices = _read_all(days, lambda day: [str(date.fromisoformat(day["departure_date"])), _price(day["price"])])
        self.store.keep_answer(key, prices, now_utc())
        return prices

    # Requests

    def _known(self, key: str, valid: timedelta) -> list | None:
        return self.store.kept_answer(key, now_utc() - valid)

    def _ask(self, method: str, asked: dict, direct: bool) -> dict:
        # Counted before it is sent, because an answer lost on the way may cost as well.
        if not self.store.spend(self.id, now_utc().astimezone(WARSAW).date(), self.total, self.daily):
            raise LimitReached
        body = {**asked, "adults": 1, "market": "PL", **({"max_stops": 0} if direct else {})}
        try:
            text = self.post(API + method, {"X-Api-Key": self.key}, body)
        except SourceError as error:
            if error.http_code in (404, 424):
                return {}  # No such route, or no answer for these dates. Not a fault.
            raise
        try:
            answer = json.loads(text)
            if not isinstance(answer, dict) or not isinstance(answer.get("itineraries", answer.get("dates")), list):
                raise TypeError("no list of fares")
        except (TypeError, ValueError) as error:
            raise SourceError(PARSE_ERROR, f"Unknown answer: {type(error).__name__} {error}") from error
        return answer


def _is_cached(offer: dict) -> bool:
    return offer["sourceId"] == CACHED and offer["returnDate"] is not None


def _replace(offers: list[dict], live: list[dict]) -> list[dict]:
    """A live price takes the place of the cached one of the same airline and dates, also when it is higher.

    An airline missing from the answer proves nothing, so its cached price stays, with its date.
    """
    fresh = {(_dates(trip), trip["airline"]) for trip in live}
    kept = [offer for offer in offers if not (_is_cached(offer) and (_dates(offer), offer["airline"]) in fresh)]
    return kept + [trip for trip in live if trip not in kept]


def _best(trips: list[dict], fits) -> list[dict]:
    """The cheapest trip of each airline, of the few cheapest airlines."""
    best = {}
    for trip in trips:
        if fits(trip):
            best.setdefault(trip["airline"], trip)
    return list(best.values())[:MAX_AIRLINES]


def _dates(offer: dict) -> tuple[str, str, str, str]:
    return offer["origin"], offer["destination"], offer["departDate"], offer["returnDate"]


def _trip_key(origin: str, destination: str, depart: str, back: str, direct: bool) -> str:
    return "|".join(("trip", origin, destination, depart, back, "direct" if direct else "any"))


def _stay(query: SearchQuery) -> int | None:
    """The length nearest to the middle of the asked range that fits the weekdays of both flights."""
    shortest, longest = query.trip_length
    leaves = query.depart_weekdays or frozenset(DAYS)
    returns = query.return_weekdays or frozenset(DAYS)
    fitting = [
        stay
        for stay in range(shortest, longest + 1)
        if any(DAYS[(DAYS.index(day) + stay) % 7] in returns for day in leaves)
    ]
    return min(fitting, key=lambda stay: abs(stay - (shortest + longest) / 2), default=None)


def _list(answer: dict, name: str) -> list:
    return answer.get(name) or []


def _is_real(fare: dict) -> bool:
    """Ignav may add an estimate, or a bare link with the price 0; neither is a price to announce."""
    try:
        return fare["price"]["status"] == "verified" and fare["price"]["amount"] != 0 and bool(fare["outbound"]["segments"])
    except (KeyError, TypeError):
        return True  # Unknown shape: left for the reader, which reports it.


def _trip(fare: dict, answer: dict) -> dict | None:
    """None for what the app cannot show as one trip: two airlines on direct flights, or another airport on the way back."""
    there, back = fare["outbound"]["segments"], fare["inbound"]["segments"]
    origin, destination = there[0]["departure_airport"], there[-1]["arrival_airport"]
    if (back[0]["departure_airport"], back[-1]["arrival_airport"]) != (destination, origin):
        return None
    airlines = [_airline(part) for part in (*there, *back)]
    if len(there) == len(back) == 1 and airlines[0] != airlines[1]:
        return None
    depart = datetime.fromisoformat(there[0]["departure_time_local"])
    home = datetime.fromisoformat(back[0]["departure_time_local"])
    link = _link(airlines[0], origin, destination, depart.date(), home.date())
    price = _price(fare["price"])
    offer = make_offer(Ignav.id, airlines[0], origin, destination, depart, home, price, "PLN", link)
    offer["stops"] = max(len(there), len(back)) - 1
    offer["fetchedAt"] = _seen(answer) or offer["fetchedAt"]
    return offer


def _price(price: dict) -> float:
    if price["currency"] != "PLN" or float(price["amount"]) <= 0:
        raise ValueError("not a price in PLN")
    return float(price["amount"])


def _airline(segment: dict) -> str:
    code = segment["marketing_carrier_code"]
    if not isinstance(code, str) or len(code) != 2:
        raise ValueError("unknown airline")
    return BRANDS.get(code, code)


def _seen(answer: dict) -> str | None:
    """Ignav may repeat an answer from the last half an hour, and says when it got it."""
    try:
        seen = datetime.fromisoformat(answer["observed_at"])
        return min(seen, now_utc()).strftime("%Y-%m-%dT%H:%M:%SZ") if seen.utcoffset() == timedelta(0) else None
    except (KeyError, TypeError, ValueError):
        return None


def _link(airline: str, origin: str, destination: str, depart: date, back: date) -> str:
    """The airline's page when its address is known; a link from Ignav would cost another request."""
    if airline == "W6":
        return wizzair_url(origin, destination, depart, back, 1)
    question = f"Flights from {origin} to {destination} on {depart} through {back}"
    return "https://www.google.com/travel/flights?" + urlencode({"q": question, "hl": "pl", "curr": "PLN"})
