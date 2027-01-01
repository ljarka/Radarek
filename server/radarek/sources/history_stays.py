"""Prices of stays from Booking, Expedia, Agoda and others, kept as a history.

The address, the name and the key come from the settings of the server, never from the repository. The terms of the
service allow personal use and say nothing about keeping prices; the owner knows that the key may be blocked for it
(docs/decisions/0014). A blocked key is never replaced with a new one.
"""

import json
import re
import threading
import time
import uuid
from urllib.parse import urlencode

from ..config import StayService
from ..model import PARSE_ERROR
from ..rates import Rates
from ..stays import Box, Listing, Party, StaySource
from .base import SourceError, http_get

# 120 requests a minute are allowed; this makes 80 at most.
PAUSE_SECONDS = 0.75
ID = re.compile(r"^prop_[0-9a-f]{8,64}$")
KINDS = {
    "hotel": "HOTEL",
    "apartment": "APARTMENT",
    "house": "HOUSE",
    "villa": "HOUSE",
    "holiday-home": "HOUSE",
    "bb": "GUESTHOUSE",
    "hostel": "HOSTEL",
    "farmstay": "FARM",
}
AMENITIES = {
    "parking": "PARKING",
    "spa": "SPA",
    "pool": "POOL",
    "pets-allowed": "PETS",
    "kitchen": "KITCHEN",
    "wi-fi": "WIFI",
    "for-families": "FAMILY",
}
SITES = {"Hotels": "Hotels.com", "HotelsCom": "Hotels.com", "TripCom": "Trip.com", "Trip": "Trip.com"}


def new_key(api: str, post=http_get) -> str:
    answer = read_answer(post(f"{api}/keys", {"Content-Type": "application/json"}, b"{}"))
    key = answer.get("key")
    if not isinstance(key, str) or not key.isascii() or not key.isprintable():
        raise SourceError(PARSE_ERROR, "Niezrozumiała odpowiedź z kluczem")
    return key


class HistoryStays(StaySource):
    id = "history"
    page = 21

    def __init__(self, service: StayService, http=http_get, rates: Rates | None = None, pause: float = PAUSE_SECONDS):
        self.name = service.name
        self.api = service.api
        self.key = service.key
        self.http = http
        self.rates = rates or Rates()
        self.pause = pause
        self.turn = threading.Lock()
        self.next_at = 0.0

    def in_box(self, box: Box, party: Party, max_per_night: float | None = None) -> list[Listing]:
        body = {
            "location": {"type": "bbox", "value": {"nw": [box.north, box.west], "se": [box.south, box.east]}},
            "dates": {"check_in": party.check_in.isoformat(), "check_out": party.check_out.isoformat()},
            "guests": {"adults": party.adults, "children_ages": list(party.children)},
            # With PLN it answers without prices.
            "currency": "EUR",
            "user_country": "PL",
            "language": "pl",
            "page": {"limit": 100},
        }
        if max_per_night is not None:
            body["filters"] = {"price_max_eur": max_per_night}
        answer = self._ask("/search/stays", json.dumps(body).encode())
        places = answer.get("results")
        if not isinstance(places, list):
            raise SourceError(PARSE_ERROR, "Niezrozumiała odpowiedź o noclegach")
        listings = [self._listing(place, party) for place in places]
        # The box is only a hint to it: places across the border come back too.
        return [one for one in listings if one.offers and one.stay.pop("country") == "PL"]

    def owns(self, id: str) -> bool:
        return bool(ID.match(id))

    def one(self, id: str, party: Party) -> Listing:
        question = {
            "check_in": party.check_in.isoformat(),
            "check_out": party.check_out.isoformat(),
            "adults": party.adults,
            # The same names as in a search would be ignored; children under two are counted apart.
            "children": sum(age >= 2 for age in party.children),
            "infants": sum(age < 2 for age in party.children),
            "currency": "EUR",
            "user_country": "PL",
            "language": "pl",
        }
        listing = self._listing(self._ask(f"/properties/{id}?{urlencode(question)}"), party)
        listing.stay.pop("country")
        return listing

    def _ask(self, path: str, body: bytes | None = None) -> dict:
        with self.turn:
            wait = self.next_at - time.monotonic()
            if wait > 0:
                time.sleep(wait)
            self.next_at = time.monotonic() + self.pause
        headers = {"Authorization": f"Bearer {self.key}"}
        if body is not None:
            headers |= {"Content-Type": "application/json", "Idempotency-Key": str(uuid.uuid4())}
        return read_answer(self.http(self.api + path, headers, body))

    def _listing(self, place: dict, party: Party) -> Listing:
        try:
            offers = sorted(
                (self._offer(offer, party) for offer in place.get("offers") or []), key=lambda offer: offer["total"]
            )
            best = offers[0] if offers else None
            photos = [image["url"] for image in place.get("images") or []]
            stay = {
                "id": place["id"],
                "name": place["name"],
                "kind": KINDS.get(place["property_type"], "OTHER"),
                "place": place["location"]["city"],
                "country": place["location"]["country"],
                "lat": float(place["location"]["lat"]),
                "lon": float(place["location"]["lon"]),
                "area": None,
                # Zero stands for a place that nobody has rated.
                "rating": float(place["rating"]) or None,
                "reviews": place.get("rating_count") or 0,
                "photo": next(iter(photos), place.get("thumbnail_url")),
                "checkIn": party.check_in.isoformat(),
                "nights": party.nights,
                "total": best and best["total"],
                "perNight": best and best["perNight"],
                "site": best and best["site"],
                "breakfast": bool(best and best["breakfast"]),
                "freeCancellation": bool(best and best["freeCancellation"]),
                "amenities": [AMENITIES[code] for code in place.get("amenities") or [] if code in AMENITIES],
                "similarPerNight": None,
                "similarCount": 0,
            }
        except (KeyError, TypeError, ValueError, AttributeError) as error:
            raise SourceError(PARSE_ERROR, f"Niezrozumiały nocleg: {error!r}") from error
        return Listing(stay, offers, photos)

    def _offer(self, offer: dict, party: Party) -> dict:
        total = self.rates.to_pln({"price": float(offer["amount"]), "currency": offer["currency"]})
        if total is None:
            raise SourceError(PARSE_ERROR, "Brak kursu waluty, w której podano ceny")
        url = offer.get("deeplink_url") or ""
        return {
            "site": SITES.get(offer["ota"], offer["ota"]),
            "total": round(total["price"], 2),
            "perNight": round(total["price"] / party.nights, 2),
            "breakfast": bool(offer.get("breakfast_included")),
            "freeCancellation": bool(offer.get("refundable")),
            "url": url if url.startswith("https://") else None,
        }


def read_answer(text: str) -> dict:
    try:
        answer = json.loads(text)
    except ValueError as error:
        raise SourceError(PARSE_ERROR, "Odpowiedź nie jest w formacie JSON") from error
    if not isinstance(answer, dict):
        raise SourceError(PARSE_ERROR, "Niezrozumiała odpowiedź")
    return answer
