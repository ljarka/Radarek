"""Looks at every region once a day, so that the app knows what a stay usually costs, and looks after what is watched."""

import logging
import statistics
import threading
from datetime import date, datetime, timedelta

from .model import BadRequest, instant, now_utc
from .sources.base import SourceError
from .stay_match import SAME_KM, same_place
from .stays import AREAS, Party, Stays, area_ids

log = logging.getLogger("radarek")
SCAN_EVERY = timedelta(hours=20)
WATCH_EVERY = timedelta(hours=6)
WEEKENDS = 8
PAUSE_SECONDS = 2
SCAN_REQUESTS = 12
MAX_WATCHES = 50

ENOUGH_DAYS = 14
USUAL_DAYS = 60
BELOW = 0.8
LOWEST_BELOW = 0.9
GOOD_RATING = 4.5
GOOD_REVIEWS = 10
DEALS_OF_ONE_LOOK = 6
MAX_DEALS = 40
# The cheapest place is kept for each of them: almost anything is cheaper when the rating does not matter.
RATINGS = (0, 4, 4.5)
SHOWN_RATING = "4"
REASONS = ("BELOW_USUAL", "LOWEST_YET", "BELOW_SIMILAR")


def scanned_areas() -> list[str]:
    """Regions that people go to. A city is scanned only when it is watched, the big regions are only searched."""
    return [id for id, area in AREAS.items() if area.deals]


def weekends(today: date) -> list[date]:
    """The coming Fridays. Today counts only as long as one can still arrive, so it starts from tomorrow."""
    first = today + timedelta(days=(4 - today.weekday()) % 7 or 7)
    return [first + timedelta(days=7 * week) for week in range(WEEKENDS)]


def usual(history: list[dict], today: date) -> tuple[float | None, int, float | None]:
    """The median and the lowest price of earlier days, and how many of them there are. Two weeks are the least."""
    first = (today - timedelta(days=USUAL_DAYS)).isoformat()
    earlier = [day["price"] for day in history if first <= day["date"] < today.isoformat()]
    if len(earlier) < ENOUGH_DAYS:
        return None, len(earlier), None
    return round(statistics.median(earlier), 2), len(earlier), min(earlier)


def judge(stay: dict, history: list[dict], today: date) -> None:
    """Adds what the price usually is and why it is a deal, if it is one."""
    median, days, lowest = usual(history, today)
    price, similar = stay["perNight"], stay["similarPerNight"]
    reason = None
    if median and price <= median * BELOW:
        reason = "BELOW_USUAL"
    elif median and price < lowest and price <= median * LOWEST_BELOW:
        reason = "LOWEST_YET"
    elif similar and price <= similar * BELOW:
        reason = "BELOW_SIMILAR"
    good = (stay["rating"] or 0) >= GOOD_RATING and stay["reviews"] >= GOOD_REVIEWS
    stay |= {"usualPerNight": median, "daysSeen": days, "reason": reason if good else None}


def _order(deal: dict) -> tuple:
    from_what = deal["similarPerNight"] if deal["reason"] == "BELOW_SIMILAR" else deal["usualPerNight"]
    return REASONS.index(deal["reason"]), deal["perNight"] / from_what


class StayScanner:
    def __init__(self, stays: Stays):
        self.stays = stays
        self.store = stays.store
        self.stopping = threading.Event()

    def run_forever(self) -> None:
        while not self.stopping.wait(PAUSE_SECONDS):
            try:
                if not self.step(now_utc()):
                    self.stopping.wait(60)
            except SourceError as error:
                log.warning("Stays: %s", error)
                self.stopping.wait(600)
            except Exception:
                log.exception("Stays: a check failed")
                self.stopping.wait(600)

    def step(self, now: datetime) -> bool:
        """Does the most urgent thing. False when there is nothing to do."""
        for watch in self.store.stay_watches():
            old = watch["checkedAt"] is None or watch["checkedAt"] < instant(now - WATCH_EVERY)
            if watch["body"]["kind"] == "PLACE" and old and watch["body"]["checkIn"] >= now.date().isoformat():
                self._check_place(watch, now)
                return True
        times = self.store.shelf_times()
        due = [
            (times.get((area, party.key, party.check_in.isoformat()), ""), party.check_in, area, party)
            for area, party in self._looks(now.date())
        ]
        due = [look for look in due if look[0] < instant(now - SCAN_EVERY)]
        if not due:
            return False
        # Never seen first, then the oldest; among equals the nearest weekend.
        _, _, area, party = min(due, key=lambda look: look[:3])
        self._look(area, party, now)
        return True

    def _looks(self, today: date) -> set[tuple[str, Party]]:
        wanted = {(area, (2, 2, ())) for area in scanned_areas()}
        for watch in self.store.stay_watches():
            if watch["body"]["kind"] == "AREA":
                party = Party.parse({**watch["body"], "checkIn": today.isoformat()}, today)
                wanted.add((watch["body"]["area"], (party.nights, party.adults, party.children)))
        return {(area, Party(day, *people)) for area, people in wanted for day in weekends(today)}

    def _look(self, area: str, party: Party, now: datetime) -> None:
        found = self.stays.look_through([AREAS[area]], party, SCAN_REQUESTS)
        stays = [listing.stay for listing in found.listings.values()]
        check_in, today = party.check_in.isoformat(), now.date()
        history = self.store.stay_history([stay["id"] for stay in stays], check_in, party.key)
        for stay in stays:
            judge(stay, history.get(stay["id"], []), today)
        cheapest = {}
        for rating in RATINGS:
            fitting = [stay for stay in stays if (stay["rating"] or 0) >= rating]
            if fitting:
                cheapest[str(rating)] = min(fitting, key=lambda stay: stay["perNight"])
        deals = sorted((stay for stay in stays if stay["reason"]), key=_order)[:DEALS_OF_ONE_LOOK]
        self.store.record_stays({stay["id"]: stay["perNight"] for stay in stays}, check_in, party.key, today)
        self.store.put_on_shelf(area, party.key, check_in, {"cheapest": cheapest, "deals": deals}, now)
        for watch in self.store.stay_watches():
            if watch["body"]["kind"] == "AREA" and watch["body"]["area"] == area:
                self._answer_area(watch, now)

    def _answer_area(self, watch: dict, now: datetime) -> None:
        body = watch["body"]
        party = Party.parse({**body, "checkIn": now.date().isoformat()}, now.date())
        looks = [look for look in self.store.shelf(party.key, now.date()) if look["area"] == body["area"]]
        rating = str(body["minRating"])
        stays = [look["cheapest"][rating] for look in looks if rating in look["cheapest"]]
        best = min(stays, key=lambda stay: stay["perNight"], default=None)
        place = f"area:{body['area']}:{rating}"
        if best:
            self.store.record_stays({place: best["perNight"]}, "", party.key, now.date())
        history = self.store.stay_history([place], "", party.key).get(place, [])
        self.store.answer_stay_watch(watch["id"], {"stay": best, "history": history}, now)

    def _check_place(self, watch: dict, now: datetime) -> None:
        body = watch["body"]
        party = Party.parse(body, now.date())
        stay = self.details(body["placeId"], party, now)["stay"]
        history = self._history(body["placeId"], party)
        self.store.answer_stay_watch(
            watch["id"], {"stay": stay if stay["perNight"] else None, "history": history}, now
        )

    def _history(self, place: str, party: Party) -> list[dict]:
        return self.store.stay_history([place], party.check_in.isoformat(), party.key).get(place, [])

    def details(self, place: str, party: Party, now: datetime) -> dict:
        """One place with its price now and on earlier days."""
        answer = self.stays.one(place, party) | {"twin": None}
        if self.stays.is_live(place):
            return answer | self._twin(answer["stay"], party, now)
        stay = answer["stay"]
        known = self._history(place, party)
        # The chart continues for what is watched or scanned; a place looked at once needs none.
        watched = any(watch["body"].get("placeId") == place for watch in self.store.stay_watches())
        if stay["perNight"] and (known or watched):
            self.store.record_stays({place: stay["perNight"]}, party.check_in.isoformat(), party.key, now.date())
        if stay["perNight"]:
            judge(stay, known, now.date())
        else:
            stay |= {"usualPerNight": None, "daysSeen": len(known), "reason": None}
        return answer | {"history": self._history(place, party), "source": self.stays.state(), "error": None}

    def _twin(self, stay: dict, party: Party, now: datetime) -> dict:
        """
        The same place in the source that has a history, found anew every time. Its price, offers and history are told
        apart from those of the live source, and only they may be stored.
        """
        stay |= {"usualPerNight": None, "daysSeen": 0, "reason": None}
        twin = {"source": self.stays.state(), "stay": None, "offers": [], "error": None}
        history = []
        try:
            found = None
            for km in (SAME_KM, SAME_KM / 3):  # In a town centre the first answer may be too full to have it.
                found = found or same_place(stay, self.stays.near(stay, party, km))
            if found:
                same = self.details(found["id"], party, now)
                twin |= {"stay": same["stay"], "offers": same["offers"]}
                history = same["history"]
        except SourceError as error:
            twin |= {"source": self.stays.state(), "error": {"status": error.status, "message": str(error)[:300]}}
        return {"twin": twin, "history": history, "source": self.stays.state(self.stays.live), "error": None}

    def place(self, id: str, body: dict) -> dict:
        """[details] for the app; the history stays readable when the source is silent."""
        now = now_utc()
        party = Party.parse(body, now.date())
        live = self.stays.is_live(id)
        try:
            return self.details(id, party, now)
        except SourceError as error:
            return {
                "stay": None,
                "offers": [],
                "photos": [],
                "similar": [],
                "checkedAt": None,
                "history": self._history(id, party),
                "source": self.stays.state(self.stays.live if live else None),
                "twin": None,
                "error": {"status": error.status, "message": str(error)[:300]},
            }

    def deals(self) -> dict:
        """What the last looks at the regions found, for two people and the coming weekends."""
        today = now_utc().date()
        looks = self.store.shelf(Party(today, 2, 2).key, today + timedelta(days=1))
        regions = set(scanned_areas())
        looks = [look for look in looks if look["area"] in regions]
        best: dict[str, dict] = {}
        for deal in sorted((deal for look in looks for deal in look["deals"]), key=_order):
            best.setdefault(deal["id"], deal)
        return {
            "source": self.stays.state(),
            "checkedAt": max((look["checkedAt"] for look in looks), default=None),
            "regions": len({look["area"] for look in looks}),
            "daysCollected": self.store.stay_days(),
            "daysNeeded": ENOUGH_DAYS,
            "deals": list(best.values())[:MAX_DEALS],
            "weekends": [
                {"area": look["area"], "checkIn": look["checkIn"], "stay": look["cheapest"].get(SHOWN_RATING)}
                for look in looks
            ],
        }

    def watch(self, items: list) -> dict:
        today = now_utc().date()
        accepted, rejected = {}, []
        for index, item in enumerate(items[:MAX_WATCHES]):
            try:
                accepted[item["id"]] = _watch(item, today, self.stays)
            except (BadRequest, KeyError, TypeError) as error:
                rejected.append({"index": index, "error": str(error)})
        self.store.replace_stay_watches(accepted)
        now = now_utc()
        for watch in self.store.stay_watches():
            # Regions are looked at anyway, so there is often an answer already.
            if watch["answer"] is None and watch["body"]["kind"] == "AREA":
                self._answer_area(watch, now)
        return {"accepted": len(accepted), "rejected": rejected}

    def watched(self) -> dict:
        return {
            "source": self.stays.state(),
            "watches": [
                {"id": watch["id"], "checkedAt": watch["checkedAt"], **(watch["answer"] or {"stay": None, "history": []})}
                for watch in self.store.stay_watches()
            ],
        }


def _watch(item: dict, today: date, stays: Stays) -> dict:
    if not isinstance(item["id"], str) or not 1 <= len(item["id"]) <= 64:
        raise BadRequest("wrong id")
    people = {name: item[name] for name in ("nights", "adults", "children") if name in item}
    if item["kind"] == "AREA":
        area = area_ids({"areas": [item["area"]]})[0]
        if AREAS[area].kind == "REGION" and not AREAS[area].deals:
            raise BadRequest("this region is too big to watch")
        # 4.0 of the app is the same as 4 here, also as a name in the stored answers.
        rating = next((known for known in RATINGS if known == item.get("minRating", 0)), None)
        if rating is None:
            raise BadRequest("wrong rating")
        Party.parse({**people, "checkIn": today.isoformat()}, today)
        return {"kind": "AREA", "area": area, "minRating": rating, **people}
    if item["kind"] != "PLACE" or not any(source.owns(item["placeId"]) for source in stays.sources):
        raise BadRequest("unknown place")
    Party.parse({**people, "checkIn": item["checkIn"]}, today)
    return {"kind": "PLACE", "placeId": item["placeId"], "checkIn": item["checkIn"], **people}
