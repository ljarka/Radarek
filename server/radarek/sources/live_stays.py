"""Today's prices of stays for a search of the owner. Nothing of them is stored (docs/decisions/0014).

The address, the name and the key come from the settings of the server, never from the repository. Written from the
documentation of the service and one test run by the owner; its answers have not been recorded.
"""

import json
import re
import threading
import time
from urllib.parse import urlencode

from ..config import StayService
from ..model import PARSE_ERROR
from ..rates import Rates
from ..stays import Box, Listing, LiveStaySource, Party
from .base import SourceError, http_get
from .history_stays import read_answer

# 5 requests a second are allowed for a test key.
PAUSE_SECONDS = 0.25
# A shorter time leaves places out of the answer.
TIMEOUT_SECONDS = 12
# Told apart from places of the other source, and safe in a path.
ID = re.compile(r"^live-([A-Za-z0-9_-]{1,40})$")
MOST_PHOTOS = 30

# The service names kinds and amenities in English; its numbers for them are not documented. The first match counts.
KINDS = (
    (r"camp|tent|caravan|boat", "OTHER"),
    (r"hostel", "HOSTEL"),
    (r"farm|agri", "FARM"),
    (r"apart|condo|flat|studio", "APARTMENT"),
    (r"guest|breakfast|homestay|inn\b|lodge|pension", "GUESTHOUSE"),
    (r"home|house|villa|chalet|cottage|bungalow|cabin", "HOUSE"),
    (r"hotel|resort|ryokan", "HOTEL"),
)
AMENITIES = (
    (r"\bnot? (allowed|available|pets|parking)", None),
    (r"parking", "PARKING"),
    (r"pool (table|towels)", None),
    (r"\bpool\b", "POOL"),
    (r"\bspa\b", "SPA"),
    (r"\bpets?\b", "PETS"),
    (r"kitchen", "KITCHEN"),
    (r"wi-?fi", "WIFI"),
    (r"family|\bkids|children's play", "FAMILY"),
)
WITH_BREAKFAST = {"BI", "BB", "HB", "FB", "AI"}


def named(text: str, patterns: tuple) -> str | None:
    return next((name for pattern, name in patterns if re.search(pattern, text, re.IGNORECASE)), None)


class LiveStays(LiveStaySource):
    id = "search"
    page = 1000
    batch = 200

    def __init__(self, service: StayService, http=http_get, rates: Rates | None = None, pause: float = PAUSE_SECONDS):
        self.name = service.name
        self.api = service.api
        self.key = service.key
        self.http = http
        self.rates = rates or Rates()
        self.pause = pause
        self.turn = threading.Lock()
        self.next_at = 0.0
        self.words: tuple[dict, dict] | None = None

    def owns(self, id: str) -> bool:
        return bool(ID.match(id))

    def check(self) -> int:
        """Asks for something small, to see whether the key works."""
        return len(self._rows("/data/hotelTypes"))

    def places(self, box: Box, number: int) -> list[Listing]:
        kinds, amenities = self._words()
        question = {
            "countryCode": "PL",
            "latitude": round((box.north + box.south) / 2, 4),
            "longitude": round((box.west + box.east) / 2, 4),
            "radius": max(1000, round(box.reach_km * 1000)),
            "limit": self.page,
            "offset": number * self.page,
        }
        found = [
            self._place(row, kinds.get(row.get("hotelTypeId")), [amenities.get(id) for id in row.get("facilityIds") or []])
            for row in self._rows(f"/data/hotels?{urlencode(question)}")
        ]
        return [Listing(stay) for stay in found]

    def prices(self, places: list[Listing], party: Party) -> list[Listing]:
        known = {ID.match(listing.stay["id"])[1]: listing for listing in places}
        offers = self._offers(list(known), party, each=1)
        return [Listing(self._priced(known[id].stay, found, party), found) for id, found in offers.items() if id in known]

    def one(self, id: str, party: Party) -> Listing:
        raw = ID.match(id)[1]
        row = self._ask(f"/data/hotel?{urlencode({'hotelId': raw, 'language': 'pl'})}").get("data")
        if not isinstance(row, dict):
            raise SourceError(PARSE_ERROR, "Niezrozumiała odpowiedź o noclegu")
        kinds, amenities = self._words()
        mine = [amenities.get(facility.get("facilityId")) for facility in row.get("facilities") or []]
        stay = self._place(row, kinds.get(row.get("hotelTypeId")), mine)
        photos = [image.get("url") for image in row.get("hotelImages") or []]
        photos = [url for url in photos if _is_safe(url)][:MOST_PHOTOS]
        offers = self._offers([raw], party, each=20).get(raw, [])
        stay["photo"] = stay["photo"] or next(iter(photos), None)
        return Listing(self._priced(stay, offers, party), offers, photos)

    def _words(self) -> tuple[dict, dict]:
        """What the numbers of kinds and amenities mean. Asked once after a start."""
        if self.words is None:
            kinds = {row.get("id"): named(str(row.get("name")), KINDS) for row in self._rows("/data/hotelTypes")}
            amenities = {
                row.get("facility_id"): named(str(row.get("facility")), AMENITIES) for row in self._rows("/data/facilities")
            }
            self.words = kinds, amenities
        return self.words

    def _place(self, row: dict, kind: str | None, amenities: list[str | None]) -> dict:
        try:
            where = row.get("location") or row
            photo = row.get("main_photo") or row.get("thumbnail")
            return {
                "id": f"live-{row['id']}",
                "name": row["name"],
                "kind": kind or "OTHER",
                "place": row.get("city") or "",
                # One place without a position is in no region; it must not spoil the whole answer.
                "lat": float(where.get("latitude") or 0),
                "lon": float(where.get("longitude") or 0),
                "area": None,
                # From 0 to 10 there, from 0 to 5 in the app.
                "rating": round(float(row["rating"]) / 2, 2) if row.get("rating") else None,
                "reviews": int(row.get("reviewCount") or 0),
                "photo": photo if _is_safe(photo) else None,
                "amenities": sorted({name for name in amenities if name}),
            }
        except (KeyError, TypeError, ValueError, AttributeError) as error:
            raise SourceError(PARSE_ERROR, f"Niezrozumiały nocleg: {error!r}") from error

    def _priced(self, place: dict, offers: list[dict], party: Party) -> dict:
        best = offers[0] if offers else None
        return place | {
            "checkIn": party.check_in.isoformat(),
            "nights": party.nights,
            "total": best and best["total"],
            "perNight": best and best["perNight"],
            "site": best and best["site"],
            "breakfast": bool(best and best["breakfast"]),
            "freeCancellation": bool(best and best["freeCancellation"]),
            "similarPerNight": None,
            "similarCount": 0,
        }

    def _offers(self, ids: list[str], party: Party, each: int) -> dict[str, list[dict]]:
        """The cheapest price of every place with a free room, for each mix of breakfast and cancelling."""
        question = {
            "hotelIds": ids,
            "checkin": party.check_in.isoformat(),
            "checkout": party.check_out.isoformat(),
            # Everyone in one room or flat, as in the other source.
            "occupancies": [{"adults": party.adults, "children": list(party.children)}],
            "currency": "PLN",
            "guestNationality": "PL",
            "maxRatesPerHotel": each,
            "limit": len(ids),
            "timeout": TIMEOUT_SECONDS,
        }
        found = {}
        for row in self._rows("/hotels/rates", json.dumps(question).encode()):
            try:
                offers = [self._offer(rate, party) for room in row.get("roomTypes") or [] for rate in room["rates"]]
                best = {}
                for offer in sorted(offers, key=lambda offer: offer["total"]):
                    best.setdefault((offer["breakfast"], offer["freeCancellation"]), offer)
                if best:
                    found[str(row["hotelId"])] = list(best.values())
            except (KeyError, TypeError, ValueError, IndexError, AttributeError) as error:
                raise SourceError(PARSE_ERROR, f"Niezrozumiała cena noclegu: {error!r}") from error
        return found

    def _offer(self, rate: dict, party: Party) -> dict:
        price = rate["retailRate"]["total"][0]
        total = self.rates.to_pln({"price": float(price["amount"]), "currency": price["currency"]})
        if total is None:
            raise SourceError(PARSE_ERROR, "Brak kursu waluty, w której podano ceny")
        return {
            "site": self.name,
            "total": round(total["price"], 2),
            "perNight": round(total["price"] / party.nights, 2),
            "breakfast": rate.get("boardType") in WITH_BREAKFAST,
            "freeCancellation": (rate.get("cancellationPolicies") or {}).get("refundableTag") == "RFN",
            # It sells only through its own interface, so there is no page to open.
            "url": None,
        }

    def _rows(self, path: str, body: bytes | None = None) -> list[dict]:
        answer = self._ask(path, body)
        rows = answer.get("data")
        # Without any free room there is an empty answer or none.
        if rows is None and (not answer or body is not None and "error" in answer):
            return []
        if not isinstance(rows, list) or not all(isinstance(row, dict) for row in rows):
            raise SourceError(PARSE_ERROR, "Niezrozumiała odpowiedź o noclegach")
        return rows

    def _ask(self, path: str, body: bytes | None = None) -> dict:
        with self.turn:
            wait = self.next_at - time.monotonic()
            if wait > 0:
                time.sleep(wait)
            self.next_at = time.monotonic() + self.pause
        text = self.http(self.api + path, {"X-API-Key": self.key, "Content-Type": "application/json"}, body)
        return read_answer(text) if text.strip() else {}


def _is_safe(url) -> bool:
    return isinstance(url, str) and url.startswith("https://")
