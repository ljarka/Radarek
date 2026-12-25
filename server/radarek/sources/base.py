import time
from dataclasses import dataclass, field

from ..model import EMPTY, OK, PARSE_ERROR, SearchQuery, instant, now_utc
from ..rates import Rates


class SourceError(Exception):
    """Why a source has no answer; [status] is one of the run statuses of the app."""

    def __init__(self, status: str, message: str, http_code: int | None = None):
        super().__init__(message)
        self.status = status
        self.http_code = http_code


@dataclass
class Found:
    """What a source collected. A source stopped halfway has both offers and an [error]."""

    offers: list[dict] = field(default_factory=list)
    error: SourceError | None = None


class Source:
    id: str
    name: str
    trust = "EXPERIMENTAL"
    airlines: frozenset[str]
    rates = Rates()

    def can_search(self, query: SearchQuery) -> bool:
        return not query.airlines or bool(self.airlines & query.airlines)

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
    }
