"""Asks the sources: for the app at once, and around the clock for the searches the app has left here."""

import logging
import random
import threading
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from . import deals
from .combine import Combiner
from .model import BLOCKED, RATE_LIMITED, OK, BadRequest, SearchQuery, instant, now_utc
from .sources.base import SourceError, failed_run, good_run
from .sources.ignav import CACHED, Ignav, LimitReached
from .store import Store, query_id

WARSAW = ZoneInfo("Europe/Warsaw")
MIN_REST = timedelta(hours=1)
MAX_REST = timedelta(hours=24)
MAX_CONFIRMED_DEALS = 2
MAX_WAIT = 3600
# An answer waits this long for a phone that lost its connection.
KEEP_JOB = timedelta(minutes=5)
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


def _history_of(offer: dict) -> str:
    """A live price is compared with the cached ones, among which it was found."""
    return CACHED if offer["sourceId"] == Ignav.id else offer["sourceId"]


def _cheapest_first(offers: list[dict]) -> list[dict]:
    return sorted(offers, key=lambda offer: offer["price"])


class Job:
    """One search running in the background; whoever asks for the same one meanwhile waits for the same answer."""

    def __init__(self):
        self.done = threading.Event()
        self.answer: dict | None = None
        self.error: Exception | None = None
        self.finished_at: datetime | None = None

    def is_useful(self, now: datetime) -> bool:
        return not self.done.is_set() or (self.error is None and now - self.finished_at < KEEP_JOB)


class Scanner:
    def __init__(
        self, store: Store, sources: list, interval_hours: float, combiner: Combiner | None = None, live: Ignav | None = None
    ):
        """[live] confirms the best cached prices before the phone hears about them."""
        self.store = store
        self.live = live
        self.combiner = combiner
        self.sources = sources
        self.interval = timedelta(hours=interval_hours)
        # One search at a time, so that the airlines never see parallel requests from here.
        self.busy = threading.Lock()
        self.stopping = threading.Event()
        self.jobs: dict[str, Job] = {}
        self.jobs_lock = threading.Lock()

    def ask(self, body: dict, wait: float | None = None) -> dict | None:
        """The answer to a search of the app, or None when it is not ready after [wait] seconds; asking again joins it.

        The phone and the loop share one search, so a new rule is not searched twice in a row.
        """
        query, key = SearchQuery.parse(body), query_id(body)
        with self.jobs_lock:
            now = now_utc()
            self.jobs = {known: job for known, job in self.jobs.items() if job.is_useful(now)}
            job = self.jobs.get(key)
            if job is None:
                job = self.jobs[key] = Job()
                threading.Thread(target=self._run, args=(job, key, query), name="search", daemon=True).start()
        if not job.done.wait(wait):
            return None
        if job.error:
            raise job.error
        if wait is None:
            # Such a caller does not come back for the same answer: the next question is a new one.
            with self.jobs_lock:
                if self.jobs.get(key) is job:
                    del self.jobs[key]
        return job.answer

    def _run(self, job: Job, key: str, query: SearchQuery) -> None:
        try:
            job.answer = self.search(query)
            self.store.set_checked(key, now_utc())
        except Exception as error:
            job.error = error
        finally:
            job.finished_at = now_utc()
            job.done.set()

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
                # With live prices to come, a cached one waits for them: the phone may ask for news at any moment.
                waits = self.live and source.id == CACHED
                self.store.record(found if keep_offers and not waits else [], run, now_utc())
                log.info("%s: %s, %d offers", source.id, run["status"], len(found))
                if run["status"] in (BLOCKED, RATE_LIMITED):
                    resting.add(source.id)
                offers += found
                runs.append(run)
            if keep_offers and self.live:
                offers = self._check_live(query, today, offers, runs)
            if query.separate_tickets and self.combiner:
                offers += self._combine(query, today, offers, resting, keep_offers)
        return {"offers": offers, "runs": runs}

    def _check_live(self, query: SearchQuery, today, offers: list[dict], runs: list[dict]) -> list[dict]:
        def fits(trip: dict) -> bool:
            return query.matches(trip, today)

        def ask():
            nonlocal offers, found
            offers = self.live.confirm(offers, query.direct_only, fits)
            found = self.live.find_far(query, today, offers)

        found = []
        run = self._ask_live(ask, lambda: sum(offer["sourceId"] == Ignav.id for offer in offers + found))
        if run:
            runs.append(run)
        # Also when Ignav rests or a question failed halfway: what is known already still counts.
        offers = self.live.settle(offers, query.direct_only, fits) + found
        self.store.record([offer for offer in offers if offer["sourceId"] in (CACHED, Ignav.id)], None, now_utc())
        return offers

    def _ask_live(self, ask, count) -> dict | None:
        """Runs [ask] unless Ignav rests. A run is recorded only when a request was made."""
        now = now_utc()
        if resting_until(self.store.recent_runs(Ignav.id), now):
            return None
        day = now.astimezone(WARSAW).date()
        before, run = self.store.spent(Ignav.id, day), None
        try:
            ask()
        except LimitReached:
            log.info("ignav: the limit of requests is reached")
        except SourceError as error:
            run = failed_run(Ignav.id, error, now)
        if run is None and self.store.spent(Ignav.id, day) != before:
            run = good_run(Ignav.id, count(), now)
        if run:
            self.store.record([], run, now)
            log.info("ignav: %s, used %d", run["status"], self.store.spent(Ignav.id, day)[0])
        return run

    def _confirm_deals(self) -> None:
        """Asks about the cached prices that look like deals; the answers wait in the store for the phone."""
        asked = 0

        def ask():
            nonlocal asked
            for _ in range(MAX_CONFIRMED_DEALS):
                found = [deal["offer"] for deal in self.deals()["deals"] if deal["usualPrice"] is not None]
                doubtful = next((offer for offer in found if self.live.is_doubtful(offer, direct=True)), None)
                if doubtful is None:
                    break
                self.live.check(doubtful, direct=True)
                asked += 1

        with self.busy:
            self._ask_live(ask, lambda: asked)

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
        if self.live:
            self._confirm_deals()
        return True

    def deals(self) -> dict:
        now = now_utc()
        today = now.astimezone(WARSAW).date()
        trips = self._fresh_trips(self.home(), now)
        since = today - deals.USUAL_FROM
        found = deals.find(
            [of_route[0] for _, of_route in trips],
            lambda offer: self.store.route_days(offer["origin"], offer["destination"], since, _history_of(offer)),
            today.isoformat(),
        )
        return {"checkedAt": max((at for at, _ in trips), default=None), "origins": self.home(), **found}

    def _fresh_trips(self, origins: list[str], now: datetime) -> list[tuple[str, list[dict]]]:
        fresh = [(at, of_route) for at, of_route in self.store.current_trips(origins) if deals.is_fresh(at, now)]
        if not self.live:
            return fresh
        return [(at, _cheapest_first(self.live.settle(of_route, direct=True))) for at, of_route in fresh]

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
                self.ask(body, wait=MAX_WAIT)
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
