"""Places to stay: questions to the source of prices, and how a price compares with similar places."""

import json
import logging
import math
import statistics
import sys
import threading
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
from datetime import date, datetime, timedelta
from pathlib import Path

from .model import BLOCKED, OK, PARSE_ERROR, RATE_LIMITED, BadRequest, instant, now_utc
from .sources.base import SourceError
from .store import Store

log = logging.getLogger("radarek")
# Long enough to go back and forth between screens without asking again.
KEEP = timedelta(minutes=15)
REST = timedelta(hours=1)
MAX_KEPT = 30
MAX_JOBS = 4
WORKERS = 4
# Requests for one search of the app; the first look at each area is always made.
MOST_REQUESTS = 32
# In a bigger box the source answers with the popular places around its middle only.
BOX_KM = 45
# So many boxes of one search; with bigger regions the boxes grow instead.
MOST_BOXES = 80
# The live source answers about circles; a bigger one reaches too far around a region.
LIVE_BOX_KM = 130
MAX_AREAS = 5
MAX_AHEAD = timedelta(days=500)
# EUR for one person a night.
CHEAP_FOR_ONE = 30

CLOSE_KM = 10
FAR_KM = 30
ENOUGH_SIMILAR = 5
SIMILAR_RATING = 0.5
# A place twice as expensive is another class, whatever its rating.
SIMILAR_PRICE = 2
# Places that people choose between. A tent and a hotel have nothing to compare.
GROUPS = {"HOTEL": 0, "GUESTHOUSE": 1, "HOSTEL": 2, "FARM": 1, "APARTMENT": 3, "HOUSE": 4}


# What one live search asks about; a region can have thousands of places.
MOST_PAGES = 5
MOST_PLACES = 3_000


class StaysOff(Exception):
    """No source of stays is turned on."""


@dataclass(frozen=True)
class Box:
    """Degrees."""

    north: float
    west: float
    south: float
    east: float

    def quarters(self) -> list["Box"]:
        lat, lon = (self.north + self.south) / 2, (self.west + self.east) / 2
        return [
            Box(self.north, self.west, lat, lon),
            Box(self.north, lon, lat, self.east),
            Box(lat, self.west, self.south, lon),
            Box(lat, lon, self.south, self.east),
        ]

    def tiles(self, km: float) -> list["Box"]:
        high, wide = self.north - self.south, self.east - self.west
        rows = math.ceil(high * 111 / km)
        columns = math.ceil(wide * 111 * math.cos(math.radians(self.north)) / km)
        return [
            Box(
                self.north - high * row / rows,
                self.west + wide * column / columns,
                self.north - high * (row + 1) / rows,
                self.west + wide * (column + 1) / columns,
            )
            for row in range(rows)
            for column in range(columns)
        ]

    @property
    def reach_km(self) -> float:
        """From the middle to a corner."""
        lat = math.radians((self.north + self.south) / 2)
        return math.hypot((self.north - self.south) * 111, (self.east - self.west) * 111 * math.cos(lat)) / 2

    @staticmethod
    def around(lat: float, lon: float, km: float) -> "Box":
        high, wide = km / 111, km / (111 * math.cos(math.radians(lat)))
        return Box(lat + high, lon - wide, lat - high, lon + wide)


class Area:
    """A region or a city of the app's map."""

    def __init__(self, id: str, kind: str, rings: list[list[float]], deals: bool = False):
        self.id = id
        self.kind = kind
        # Looked at every day. The others can only be searched.
        self.deals = deals
        self.rings = [list(zip(ring[::2], ring[1::2])) for ring in rings]
        points = [point for ring in self.rings for point in ring]
        self.box = Box(
            max(lat for _, lat in points),
            min(lon for lon, _ in points),
            min(lat for _, lat in points),
            max(lon for lon, _ in points),
        )

    def __contains__(self, place: tuple[float, float]) -> bool:
        lat, lon = place
        inside = False
        for ring in self.rings:
            for (x1, y1), (x2, y2) in zip(ring, ring[1:] + ring[:1]):
                if (y1 > lat) != (y2 > lat) and lon < (x2 - x1) * (lat - y1) / (y2 - y1) + x1:
                    inside = not inside
        return inside

    def touches(self, box: Box) -> bool:
        steps = [(step + 0.5) / 6 for step in range(6)]
        return any(
            (box.south + (box.north - box.south) * up, box.west + (box.east - box.west) * right) in self
            for up in steps
            for right in steps
        )


def load_areas() -> dict[str, Area]:
    """The app has the same file, and a test compares them."""
    return {
        area["id"]: Area(area["id"], area["kind"], area["rings"], area.get("deals", False))
        for area in json.loads(Path(__file__).with_name("stay_areas.json").read_text())
    }


AREAS = load_areas()


@dataclass(frozen=True)
class Party:
    """Who sleeps there and when."""

    check_in: date
    nights: int
    adults: int
    children: tuple[int, ...] = ()

    @property
    def check_out(self) -> date:
        return self.check_in + timedelta(days=self.nights)

    @property
    def key(self) -> str:
        """Everything but the day, for telling prices apart in the history."""
        return "-".join(map(str, (self.nights, self.adults, *self.children)))

    @property
    def people(self) -> int:
        return self.adults + len(self.children)

    @staticmethod
    def parse(body: dict, today: date) -> "Party":
        try:
            check_in = date.fromisoformat(body["checkIn"])
        except (KeyError, TypeError, ValueError):
            raise BadRequest("checkIn must be a date") from None
        if not today <= check_in <= today + MAX_AHEAD:
            raise BadRequest("checkIn is out of range")
        children = body.get("children", [])
        if not isinstance(children, list) or len(children) > 6:
            raise BadRequest("children must be a list of up to 6 ages")
        return Party(
            check_in,
            _number(body.get("nights", 2), "nights", 1, 21),
            _number(body.get("adults", 2), "adults", 1, 10),
            tuple(_number(age, "children", 0, 17) for age in children),
        )


def _number(value, name: str, low: int, high: int) -> int:
    if isinstance(value, bool) or not isinstance(value, int) or not low <= value <= high:
        raise BadRequest(f"{name} must be from {low} to {high}")
    return value


@dataclass
class Listing:
    """One place with everything a source told about it. [stay] is the app's JSON, in PLN."""

    stay: dict
    offers: list[dict] = field(default_factory=list)
    photos: list[str] = field(default_factory=list)


class StaySource:
    """Where prices of stays come from. Another one only has to answer these two questions."""

    id: str
    name: str
    # As many places in one answer mean that there are more.
    page: int
    # Far under what the service allows in a day.
    daily = 4_000

    def owns(self, id: str) -> bool:
        """Whether [id] is a place of this source."""
        raise NotImplementedError

    def in_box(self, box: Box, party: Party, max_per_night: float | None = None) -> list[Listing]:
        """Free places with prices in Poland. [max_per_night] is in EUR."""
        raise NotImplementedError

    def one(self, id: str, party: Party) -> Listing:
        """One place. Without a free room it has no offers."""
        raise NotImplementedError


class LiveStaySource(StaySource):
    """Has more places and today's prices for a search of the owner. Nothing of its answers is ever stored."""

    # As many prices in one question.
    batch: int
    daily = 1_000

    def places(self, box: Box, number: int) -> list[Listing]:
        """Page [number] of every known place around [box], still without prices."""
        raise NotImplementedError

    def prices(self, places: list[Listing], party: Party) -> list[Listing]:
        """Those of [places] that are free, with prices. At most [batch] at once."""
        raise NotImplementedError


@dataclass
class Collected:
    source: StaySource
    listings: dict[str, Listing]
    at: datetime
    error: SourceError | None = None
    # Why the live source did not answer, when this comes from another one.
    silent: SourceError | None = None


class Stays:
    def __init__(self, sources: list[StaySource], store: Store, live: LiveStaySource | None = None):
        """The first of [sources] that is not blocked gives the history. Searches of the owner go to [live] first."""
        self.sources = sources
        self.live = live
        self.store = store
        self.lock = threading.Lock()
        self.kept: dict[tuple, Collected] = {}
        self.jobs: dict[tuple, threading.Event] = {}
        self.failed: dict[tuple, Exception] = {}
        self.resting: dict[str, datetime] = {}

    @property
    def source(self) -> StaySource:
        if not self.sources:
            raise StaysOff
        return next((source for source in self.sources if not self.is_blocked(source)), self.sources[0])

    def is_blocked(self, source: StaySource) -> bool:
        return self.store.stay_block(source.id) is not None

    def is_live(self, id: str) -> bool:
        return self.live is not None and self.live.owns(id)

    def state(self, source: StaySource | None = None) -> dict:
        """Which source answers now and why it may be silent."""
        source = source or self.source
        if self.is_blocked(source):
            status = BLOCKED
        else:
            status = RATE_LIMITED if self._rests(source) else OK
        return {"id": source.id, "name": source.name, "status": status, "history": source in self.sources}

    def _rests(self, source: StaySource) -> bool:
        until = self.resting.get(source.id)
        return until is not None and now_utc() < until

    def search(self, body: dict, wait: float) -> dict | None:
        """Every place found in the named areas; None when it is not ready after [wait] seconds."""
        party, ids = Party.parse(body, now_utc().date()), area_ids(body)
        areas = [AREAS[id] for id in ids]
        first = self.live or self.source
        try:
            found = self._ready((first.id, ids, party), lambda: self._collect(areas, party), wait)
        except SourceError as error:
            return {"source": self.state(), "instead": None, "stays": [], "checkedAt": None, "error": _told(error)}
        if found is None:
            return None
        return {
            "source": self.state(found.source),
            # Who should have answered, when another source had to do it.
            "instead": self.state(self.live) | {"status": found.silent.status} if found.silent else None,
            "stays": [listing.stay for listing in found.listings.values()],
            "checkedAt": instant(found.at),
            "error": _told(found.error) if found.error else None,
        }

    def _collect(self, areas: list[Area], party: Party) -> Collected:
        """From the live source, and from the one of the history when it gives nothing."""
        if self.live is None:
            return self.look_through(areas, party)
        try:
            return self.look_live(self.live, areas, party)
        except SourceError as error:
            log.warning("%s gave no stays, asking the other source: %s", self.live.name, error)
            found = self.look_through(areas, party)
            found.silent = error
            return found

    def one(self, id: str, party: Party) -> dict:
        """One place now: what every site wants for it, photos and similar places around."""
        known = [*self.sources, self.live] if self.live else self.sources
        source = next((source for source in known if source.owns(id)), None)
        if source is None:
            raise BadRequest("unknown place")
        listing = self._ask(source, lambda: source.one(id, party))
        around = self._around(source, listing, party)
        # The list knows more about the place itself, the question about one place has the newest price.
        listed = around.get(id)
        if listed:
            listing.stay["amenities"] = listing.stay["amenities"] or listed.stay["amenities"]
            listing.stay["kind"] = listed.stay["kind"]
        similar = similar_to(listing.stay, [other.stay for other in around.values()]) if listing.offers else []
        compare(listing.stay, similar)
        return {
            "stay": listing.stay,
            "offers": listing.offers,
            "photos": listing.photos,
            "similar": [
                {"id": other["id"], "name": other["name"], "perNight": other["perNight"]}
                for other in sorted(similar, key=lambda other: other["perNight"])
            ],
            "checkedAt": instant(now_utc()),
        }

    def near(self, stay: dict, party: Party, km: float) -> list[dict]:
        """Places of the source with the history that are free around [stay]."""
        box = Box.around(stay["lat"], stay["lon"], km)
        source = self.source
        return [listing.stay for listing in self._ask(source, lambda: source.in_box(box, party))]

    def _around(self, source: StaySource, listing: Listing, party: Party) -> dict[str, Listing]:
        now = now_utc()
        with self.lock:
            for (_, _, asked), found in self.kept.items():
                fits = found.source is source and asked == party and now - found.at < KEEP
                if fits and listing.stay["id"] in found.listings:
                    return found.listings
        if not listing.offers or source is self.live:
            return {}
        try:
            box = Box.around(listing.stay["lat"], listing.stay["lon"], CLOSE_KM)
            return {other.stay["id"]: other for other in self._ask(source, lambda: source.in_box(box, party))}
        except SourceError:
            return {}  # The price is known; only the comparison is missing.

    def _ready(self, key: tuple, collect, wait: float) -> Collected | None:
        """What [collect] gave at most KEEP ago. Whoever asks for the same meanwhile waits for the same answer."""
        now = now_utc()
        with self.lock:
            self.kept = {k: found for k, found in self.kept.items() if now - found.at < KEEP}
            if key in self.kept:
                return self.kept[key]
            if key in self.failed:
                # Told once; the next question starts again.
                raise self.failed.pop(key)
            going = self.jobs.get(key)
            if going is None:
                if len(self.jobs) >= MAX_JOBS:
                    raise SourceError(RATE_LIMITED, "Serwer szuka już zbyt wielu rzeczy naraz")
                going = self.jobs[key] = threading.Event()
                threading.Thread(target=self._run, args=(key, collect, going), daemon=True).start()
        if not going.wait(wait):
            return None
        with self.lock:
            if key in self.failed:
                raise self.failed.pop(key)
            return self.kept.get(key)

    def _run(self, key: tuple, collect, done: threading.Event) -> None:
        found = error = None
        try:
            found = collect()
        except Exception as problem:  # noqa: BLE001 - whoever waits must hear about it
            log.warning("Search for stays failed: %r", problem)
            error = problem if isinstance(problem, SourceError) else SourceError(PARSE_ERROR, "Błąd serwera")
        with self.lock:
            if error:
                self.failed = {**dict(list(self.failed.items())[-MAX_KEPT:]), key: error}
            else:
                while len(self.kept) >= MAX_KEPT:
                    self.kept.pop(next(iter(self.kept)))
                self.kept[key] = found
            self.jobs.pop(key, None)
            done.set()

    def _ask(self, source: StaySource, question):
        """Every request goes through here. Refused for good means no more questions until the owner looks into it."""
        if self.is_blocked(source):
            raise SourceError(BLOCKED, f"{source.name} zablokował klucz")
        if self._rests(source):
            raise SourceError(RATE_LIMITED, f"{source.name} prosi o przerwę")
        today = now_utc().date()
        if not self.store.spend(f"stays:{source.id}", today, sys.maxsize, source.daily):
            raise SourceError(RATE_LIMITED, "Dzienny limit zapytań o noclegi jest wyczerpany")
        try:
            return question()
        except SourceError as error:
            if error.http_code in (401, 403):
                self.store.set_stay_block(source.id, now_utc())
                raise SourceError(BLOCKED, f"{source.name} zablokował klucz", error.http_code) from error
            if error.status == RATE_LIMITED:
                self.resting[source.id] = now_utc() + REST
            raise

    def look_through(self, areas: list[Area], party: Party, most: int = MOST_REQUESTS) -> Collected:
        """An answer has only [StaySource.page] places, so a full one is followed by questions about its parts."""
        source = self.source
        found, errors = {}, []

        def look(job: tuple) -> list[Listing] | None:
            _, box, limit = job
            if errors and errors[-1].status in (BLOCKED, RATE_LIMITED):
                return None
            try:
                return self._ask(source, lambda: source.in_box(box, party, limit))
            except SourceError as error:
                errors.append(error)
                return None

        jobs, km = _boxes(areas, BOX_KM), BOX_KM
        while len(jobs) > MOST_BOXES:
            km *= 1.2
            jobs = _boxes(areas, km)
        left = max(0, most - len(jobs))
        with ThreadPoolExecutor(WORKERS) as pool:
            while jobs:
                answers = list(zip(jobs, pool.map(look, jobs)))
                jobs = []
                for (area, box, limit), answer in answers:
                    for listing in answer or []:
                        if (listing.stay["lat"], listing.stay["lon"]) in area:
                            listing.stay["area"] = area.id
                            found.setdefault(listing.stay["id"], listing)
                full = [(area, box) for (area, box, limit), answer in answers if not limit and len(answer or []) >= source.page]
                # The source picks the popular places first, so the cheap ones need a question of their own.
                parts = [(area, box, CHEAP_FOR_ONE * party.people) for area, box in full]
                parts += [(area, part, None) for area, box in full for part in box.quarters() if area.touches(part)]
                jobs, left = parts[:left], left - len(parts[:left])
        return _collected(source, found, errors)

    def look_live(self, source: LiveStaySource, areas: list[Area], party: Party) -> Collected:
        """First which places there are, then what they cost on these days."""
        known, errors = {}, []
        for area, box, _ in _boxes(areas, LIVE_BOX_KM):
            for number in range(MOST_PAGES):
                page = self._ask(source, lambda: source.places(box, number))
                for listing in page:
                    if (listing.stay["lat"], listing.stay["lon"]) in area:
                        known[listing.stay["id"]] = Listing(listing.stay | {"area": area.id})
                if len(page) < source.page:
                    break
        # With too many of them, those that more people have rated.
        places = sorted(known.values(), key=lambda listing: -listing.stay["reviews"])[:MOST_PLACES]

        def ask(batch: list[Listing]) -> list[Listing]:
            if errors and errors[-1].status in (BLOCKED, RATE_LIMITED):
                return []
            try:
                return self._ask(source, lambda: source.prices(batch, party))
            except SourceError as error:
                errors.append(error)
                return []

        batches = [places[start : start + source.batch] for start in range(0, len(places), source.batch)]
        with ThreadPoolExecutor(WORKERS) as pool:
            found = {listing.stay["id"]: listing for answer in pool.map(ask, batches) for listing in answer}
        return _collected(source, found, errors)


def _boxes(areas: list[Area], km: float) -> list[tuple[Area, Box, None]]:
    """Questions that cover [areas], without any limit of the price."""
    return [(area, tile, None) for area in areas for tile in area.box.tiles(km) if area.touches(tile)]


def _collected(source: StaySource, found: dict[str, Listing], errors: list[SourceError]) -> Collected:
    """Some answers are enough; none at all with an error is a failure, not an empty region."""
    if errors and not found:
        raise errors[0]
    stays = [listing.stay for listing in found.values()]
    for stay in stays:
        compare(stay, similar_to(stay, stays))
    return Collected(source, found, now_utc(), errors[0] if errors else None)


def _told(error: SourceError) -> dict:
    return {"status": error.status, "message": str(error)[:300]}


def area_ids(body: dict) -> tuple[str, ...]:
    ids = body.get("areas")
    if not isinstance(ids, list) or not 1 <= len(ids) <= MAX_AREAS:
        raise BadRequest(f"expected from 1 to {MAX_AREAS} areas")
    if any(not isinstance(id, str) or id not in AREAS for id in ids):
        raise BadRequest("unknown area")
    return tuple(sorted(set(ids)))


def similar_to(stay: dict, stays: list[dict]) -> list[dict]:
    """Places one could take instead: the same kind, a similar rating, nearby. Too few of them say nothing."""
    if stay["rating"] is None:
        return []
    same = [
        (distance_km(stay, other), other)
        for other in stays
        if other["id"] != stay["id"]
        and other["rating"] is not None
        and GROUPS.get(other["kind"]) == GROUPS.get(stay["kind"])
        and abs(other["rating"] - stay["rating"]) <= SIMILAR_RATING
        and 1 / SIMILAR_PRICE <= other["perNight"] / stay["perNight"] <= SIMILAR_PRICE
    ]
    for reach in (CLOSE_KM, FAR_KM):
        near = [other for km, other in same if km <= reach]
        if len(near) >= ENOUGH_SIMILAR:
            return near
    return []


def compare(stay: dict, similar: list[dict]) -> None:
    stay["similarPerNight"] = round(statistics.median(other["perNight"] for other in similar), 2) if similar else None
    stay["similarCount"] = len(similar)


def distance_km(one: dict, other: dict) -> float:
    high = (one["lat"] - other["lat"]) * 111
    wide = (one["lon"] - other["lon"]) * 111 * math.cos(math.radians(one["lat"]))
    return math.hypot(high, wide)
