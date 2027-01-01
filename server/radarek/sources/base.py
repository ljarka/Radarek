import time
import urllib.error
import urllib.request
from dataclasses import dataclass, field
from datetime import date, datetime

from ..model import BLOCKED, EMPTY, NETWORK_ERROR, OK, PARSE_ERROR, RATE_LIMITED, SearchQuery, instant, now_utc
from ..rates import Rates

MAX_ANSWER_BYTES = 10_000_000


class SourceError(Exception):
    """Why a source has no answer; [status] is one of the run statuses of the app."""

    def __init__(self, status: str, message: str, http_code: int | None = None):
        super().__init__(message)
        self.status = status
        self.http_code = http_code


def http_get(url: str, headers: dict[str, str] | None = None, body: bytes | None = None) -> str:
    """With a [body] it is a POST."""
    request = urllib.request.Request(
        url, body, headers={"Accept": "application/json", "User-Agent": "Radarek", **(headers or {})}
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return response.read(MAX_ANSWER_BYTES).decode("utf-8", errors="replace")
    except urllib.error.HTTPError as error:
        status = {403: BLOCKED, 429: RATE_LIMITED}.get(error.code, NETWORK_ERROR)
        raise SourceError(status, f"HTTP {error.code}", error.code) from error
    except OSError as error:
        raise SourceError(NETWORK_ERROR, str(error)) from error


@dataclass(frozen=True)
class Flight:
    """One direct flight on a ticket of its own, for joining with others. Times are local, the price is in PLN."""

    source: str
    airline: str
    origin: str
    destination: str
    depart: datetime
    price: float
    booking_url: str
    arrive: datetime | None = None
    # Known instead of [arrive] when a source gives only the length of the flight.
    arrive_utc: datetime | None = None
    found_on: date | None = None


@dataclass
class Found:
    """What a source collected. A source stopped halfway has both offers and an [error]."""

    offers: list[dict] = field(default_factory=list)
    error: SourceError | None = None


class Source:
    id: str
    name: str
    trust = "EXPERIMENTAL"
    # Empty for a source that covers many airlines.
    airlines: frozenset[str]
    rates = Rates()

    def can_search(self, query: SearchQuery) -> bool:
        return not query.airlines or not self.airlines or bool(self.airlines & query.airlines)

    def collect(self, query: SearchQuery, today) -> Found:
        raise NotImplementedError

    def search(self, query: SearchQuery, today) -> tuple[list[dict], dict]:
        """Matching offers and the record of this run."""
        started, clock = now_utc(), time.monotonic()
        found = self.collect(query, today)
        error = found.error
        in_pln = [offer for offer in map(self.rates.to_pln, found.offers) if offer]
        if len(in_pln) < len(found.offers):
            error = SourceError(PARSE_ERROR, "Brak kursu waluty, w której linia podała ceny")
        offers = [offer for offer in in_pln if query.matches(offer, today)]
        return offers, {
            "sourceId": self.id,
            "status": error.status if error else (OK if found.offers else EMPTY),
            "offersFound": len(offers),
            "httpCode": error.http_code if error else None,
            "errorMessage": str(error)[:300] if error else None,
            "ranAt": instant(started),
            "durationMs": int((time.monotonic() - clock) * 1000),
        }


def failed_run(source_id: str, error: SourceError, at: datetime) -> dict:
    return {
        "sourceId": source_id,
        "status": error.status,
        "offersFound": 0,
        "httpCode": error.http_code,
        "errorMessage": str(error)[:300],
        "ranAt": instant(at),
        "durationMs": 0,
    }


def good_run(source_id: str, offers: int, at: datetime) -> dict:
    return {
        "sourceId": source_id,
        "status": OK,
        "offersFound": offers,
        "httpCode": None,
        "errorMessage": None,
        "ranAt": instant(at),
        "durationMs": int((now_utc() - at).total_seconds() * 1000),
    }


def make_offer(source_id, airline, origin, destination, depart, back, price, currency, booking_url) -> dict:
    """An offer in the app's JSON. [depart] and [back] are local datetimes."""
    return {
        "sourceId": source_id,
        "airline": airline,
        "origin": origin,
        "destination": destination,
        "departDate": depart.date().isoformat(),
        "returnDate": back.date().isoformat() if back else None,
        "departTime": depart.strftime("%H:%M"),
        "returnTime": back.strftime("%H:%M") if back else None,
        "stops": 0,
        "price": round(price, 2),
        "currency": currency,
        "bookingUrl": booking_url,
        "fetchedAt": instant(now_utc()),
        "originalPrice": None,
        "originalCurrency": None,
        "returnFrom": None,
        "returnTo": None,
        "returnBookingUrl": None,
        "foundOn": None,
        "tickets": [],
    }
