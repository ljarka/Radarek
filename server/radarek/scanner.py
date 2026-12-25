"""Asks the sources: for the app at once, and around the clock for the searches the app has left here."""

import logging
import random
import threading
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from . import deals
from .combine import Combiner
from .model import BLOCKED, RATE_LIMITED, OK, BadRequest, SearchQuery, instant, now_utc
from .sources.base import failed_run
from .store import Store

WARSAW = ZoneInfo("Europe/Warsaw")
MIN_REST = timedelta(hours=1)
MAX_REST = timedelta(hours=24)
log = logging.getLogger("radarek")


def resting_until(newest_first: list[dict], now: datetime) -> datetime | None:
    """After a refusal: 1 h of rest, then 2 h, 4 h, up to a day. The twin of the app's SourceHealth."""
    refusals = 0
    for run in newest_first:
        if run["status"] not in (BLOCKED, RATE_LIMITED):
            break
        refusals += 1
    if not refusals:
        return None
    rest = min(MIN_REST * 2 ** min(refusals - 1, 5), MAX_REST)
    until = datetime.fromisoformat(newest_first[0]["ranAt"]) + rest
    return until if until > now else None


class Scanner:
    def __init__(self, store: Store, sources: list, interval_hours: float, combiner: Combiner | None = None):
        self.store = store
        self.combiner = combiner
        self.sources = sources
        self.interval = timedelta(hours=interval_hours)
        # One search at a time, so that the airlines never see parallel requests from here.
        self.busy = threading.Lock()
        self.stopping = threading.Event()

    def search(self, query: SearchQuery, keep_offers: bool = True) -> dict:
        """[keep_offers] also sends what was found to the app with the next changes."""
        offers, runs, resting = [], [], set()
        today = now_utc().astimezone(WARSAW).date()
        with self.busy:
            for source in self.sources:
                if not source.can_search(query):
                    continue
                history = self.store.recent_runs(source.id)
                until = resting_until(history, now_utc())
                if until:
                    resting.add(source.id)
                    pause = f"Przerwa do {until.astimezone(WARSAW):%H:%M}"
                    runs.append({**history[0], "offersFound": 0, "errorMessage": pause})
                    continue
                found, run = source.search(query, today)
                self.store.record(found if keep_offers else [], run, now_utc())
                log.info("%s: %s, %d offers", source.id, run["status"], len(found))
                if run["status"] in (BLOCKED, RATE_LIMITED):
                    resting.add(source.id)
                offers += found
                runs.append(run)
            if query.separate_tickets and self.combiner:
                offers += self._combine(query, today, offers, resting, keep_offers)
        return {"offers": offers, "runs": runs}

    def _combine(self, query: SearchQuery, today, known: list[dict], resting: set[str], keep_offers: bool) -> list[dict]:
        trips, refusals = self.combiner.search(query, today, known, resting)
        now = now_utc()
        log.info("combined: %d offers", len(trips))
        self.store.record(trips if keep_offers else [], None, now)
        for source_id, error in refusals.items():
            # Counts as a refusal of the source itself, so that it rests.
            self.store.record([], failed_run(source_id, error, now), now)
        return trips

    def home(self) -> list[str]:
        home = self.store.home()
        return list(deals.HOME) if home is None else home

    def explore_next(self) -> bool:
        """Looks for deals from the airport that has waited longest. One airport at a time, so that the app's own
        searches do not wait long. False when all are fresh."""
        now = now_utc()
        waiting = {origin: self.store.explored_at(origin) or "" for origin in self.home()}
        origin = min(waiting, key=waiting.get, default=None)
        if origin is None or waiting[origin] >= instant(now - self.interval):
            return False
        self.store.set_explored(origin, now)
        found = self.search(deals.exploring(origin), keep_offers=False)
        # A source stopped halfway may have missed the cheapest trip, so its prices would spoil the history.
        whole = {run["sourceId"] for run in found["runs"] if run["status"] == OK}
        routes = {}
        for trip in sorted(found["offers"], key=lambda trip: trip["price"]):
            if trip["sourceId"] in whole:
                routes.setdefault((trip["sourceId"], trip["destination"]), []).append(trip)
        self.store.record_route_days(list(routes.values()), now.astimezone(WARSAW).date(), now)
        return True

    def deals(self) -> dict:
        now = now_utc()
        today = now.astimezone(WARSAW).date()
        trips = self._fresh_trips(self.home(), now)
        since = today - deals.USUAL_FROM
        found = deals.find(
            [of_route[0] for _, of_route in trips],
            lambda offer: self.store.route_days(offer["origin"], offer["destination"], since, offer["sourceId"]),
            today.isoformat(),
        )
        return {"checkedAt": max((at for at, _ in trips), default=None), "origins": self.home(), **found}

    def _fresh_trips(self, origins: list[str], now: datetime) -> list[tuple[str, list[dict]]]:
        return [(at, of_route) for at, of_route in self.store.current_trips(origins) if deals.is_fresh(at, now)]

    def route(self, origin: str, destination: str) -> dict:
        now = now_utc()
        today = now.astimezone(WARSAW).date()
        days = self.store.route_days(origin, destination)
        since, until = (today - deals.USUAL_FROM).isoformat(), today.isoformat()
        usual = deals.usual_price([day for day in days if since <= day["date"] < until])
        trips = [
            trip
            for _, of_route in self._fresh_trips([origin], now)
            for trip in of_route
            if trip["destination"] == destination
        ]
        return {"days": days, "usualPrice": usual, "trips": sorted(trips, key=lambda trip: trip["price"])}

    def check_next(self) -> bool:
        """Repeats the search that has waited longest. False when all are fresh."""
        due = self.store.due_query(now_utc() - self.interval)
        if due is None:
            return False
        query_id, body = due
        try:
            query = SearchQuery.parse(body)
            first, last = query.depart_range(now_utc().astimezone(WARSAW).date())
            if last > now_utc().astimezone(WARSAW).date():
                self.search(query)
        except BadRequest as error:
            log.warning("Skipping a saved search: %s", error)
        finally:
            # Also after a failure, so that one bad search cannot hold up the others.
            self.store.set_checked(query_id, now_utc())
        return True

    def run_forever(self) -> None:
        while not self.stopping.is_set():
            try:
                # Both take a turn, so that neither the searches nor the deals wait for the other.
                checked = any([self.check_next(), self.explore_next()])
            except Exception:  # The loop must outlive any single surprise; it is logged in full.
                log.exception("A check failed")
                checked = True
            self.stopping.wait(random.uniform(20, 60) if checked else 60)
