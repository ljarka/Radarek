"""Asks the sources: for the app at once, and around the clock for the searches the app has left here."""

import logging
import random
import threading
from datetime import datetime, timedelta
from zoneinfo import ZoneInfo

from .model import BLOCKED, RATE_LIMITED, BadRequest, SearchQuery, now_utc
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
    def __init__(self, store: Store, sources: list, interval_hours: float):
        self.store = store
        self.sources = sources
        self.interval = timedelta(hours=interval_hours)
        # One search at a time, so that the airlines never see parallel requests from here.
        self.busy = threading.Lock()
        self.stopping = threading.Event()

    def search(self, query: SearchQuery) -> dict:
        offers, runs = [], []
        today = now_utc().astimezone(WARSAW).date()
        with self.busy:
            for source in self.sources:
                if not source.can_search(query):
                    continue
                history = self.store.recent_runs(source.id)
                until = resting_until(history, now_utc())
                if until:
                    pause = f"Przerwa do {until.astimezone(WARSAW):%H:%M}"
                    runs.append({**history[0], "offersFound": 0, "errorMessage": pause})
                    continue
                found, run = source.search(query, today)
                self.store.record(found, run, now_utc())
                log.info("%s: %s, %d offers", source.id, run["status"], len(found))
                offers += found
                runs.append(run)
        return {"offers": offers, "runs": runs}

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
                checked = self.check_next()
            except Exception:  # The loop must outlive any single surprise; it is logged in full.
                log.exception("A check failed")
                checked = True
            self.stopping.wait(random.uniform(20, 60) if checked else 60)
