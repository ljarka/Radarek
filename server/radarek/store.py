"""Everything the server remembers, in one SQLite file."""

import hashlib
import json
import secrets
import sqlite3
from contextlib import contextmanager
from datetime import date, datetime, timedelta
from pathlib import Path

from .model import BadRequest, canonical, instant

SCHEMA = """
CREATE TABLE IF NOT EXISTS meta (name TEXT PRIMARY KEY, value TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS queries (id TEXT PRIMARY KEY, body TEXT NOT NULL, checked_at TEXT);
CREATE TABLE IF NOT EXISTS offers (
    id INTEGER PRIMARY KEY AUTOINCREMENT, flight TEXT NOT NULL, price REAL NOT NULL,
    fetched_at TEXT NOT NULL, body TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS offers_flight ON offers (flight, id);
CREATE TABLE IF NOT EXISTS runs (
    id INTEGER PRIMARY KEY AUTOINCREMENT, source_id TEXT NOT NULL, status TEXT NOT NULL,
    ran_at TEXT NOT NULL, body TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS runs_source ON runs (source_id, id);
CREATE TABLE IF NOT EXISTS route_prices (
    origin TEXT NOT NULL, destination TEXT NOT NULL, source TEXT NOT NULL, day TEXT NOT NULL, lowest REAL NOT NULL,
    seen_at TEXT NOT NULL, body TEXT NOT NULL, PRIMARY KEY (origin, destination, source, day)
);
CREATE TABLE IF NOT EXISTS spent (source TEXT NOT NULL, day TEXT NOT NULL, count INTEGER NOT NULL, PRIMARY KEY (source, day));
CREATE TABLE IF NOT EXISTS answers (id TEXT PRIMARY KEY, at TEXT NOT NULL, body TEXT NOT NULL);
CREATE TABLE IF NOT EXISTS stay_prices (
    place TEXT NOT NULL, check_in TEXT NOT NULL, party TEXT NOT NULL, day TEXT NOT NULL, price REAL NOT NULL,
    PRIMARY KEY (place, check_in, party, day)
) WITHOUT ROWID;
CREATE TABLE IF NOT EXISTS stay_shelf (
    area TEXT NOT NULL, party TEXT NOT NULL, check_in TEXT NOT NULL, checked_at TEXT NOT NULL, body TEXT NOT NULL,
    PRIMARY KEY (area, party, check_in)
);
CREATE TABLE IF NOT EXISTS stay_watches (id TEXT PRIMARY KEY, body TEXT NOT NULL, checked_at TEXT, answer TEXT);
CREATE TABLE IF NOT EXISTS ideas (
    id TEXT PRIMARY KEY, text TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'NEW', reply TEXT,
    created_at TEXT NOT NULL, deleted INTEGER NOT NULL DEFAULT 0
);
"""

STATUSES = ("NEW", "PLANNED", "DONE", "REJECTED")
PAGE = 500
MAX_IDEA = 4_000
KEEP_OFFERS = timedelta(days=60)
KEEP_RUNS = timedelta(days=14)
KEEP_ANSWERS = timedelta(days=2)
KEEP_ROUTE_DAYS = timedelta(days=400)

# An unchanged price is written again only after this time, so that the history stays small.
REPEAT_AFTER = timedelta(hours=12)


def _move_route_days(db: sqlite3.Connection) -> None:
    """Before 0.5 the history of a route did not say from which source it was; it was all Ryanair."""
    if db.execute("SELECT 1 FROM sqlite_master WHERE name = 'route_days'").fetchone():
        db.execute(
            "INSERT OR IGNORE INTO route_prices "
            "SELECT origin, destination, 'ryanair', day, lowest, seen_at, body FROM route_days"
        )
        db.execute("DROP TABLE route_days")


def query_id(body: dict) -> str:
    return hashlib.sha256(canonical(body).encode()).hexdigest()


class Store:
    def __init__(self, file: Path):
        self.file = file
        file.parent.mkdir(parents=True, exist_ok=True)
        with self._open() as db:
            db.execute("PRAGMA journal_mode=WAL")
            db.executescript(SCHEMA)
            _move_route_days(db)
            # Tells the app's cursor of this database from one of an earlier, deleted database.
            db.execute("INSERT OR IGNORE INTO meta VALUES ('instance', ?)", (secrets.token_hex(4),))
            self.instance = db.execute("SELECT value FROM meta WHERE name = 'instance'").fetchone()[0]

    @contextmanager
    def _open(self):
        db = sqlite3.connect(self.file, timeout=30)
        db.row_factory = sqlite3.Row
        try:
            with db:
                yield db
        finally:
            db.close()

    # Searches to repeat

    def replace_queries(self, bodies: list[dict]) -> None:
        """Keeps when an unchanged search was last checked, so that sending the list again costs nothing."""
        texts = {query_id(body): canonical(body) for body in bodies}
        with self._open() as db:
            known = {row["id"] for row in db.execute("SELECT id FROM queries")}
            db.executemany("DELETE FROM queries WHERE id = ?", [(key,) for key in known - texts.keys()])
            db.executemany(
                "INSERT INTO queries (id, body) VALUES (?, ?)",
                [(key, text) for key, text in texts.items() if key not in known],
            )

    def due_query(self, before: datetime) -> tuple[str, dict] | None:
        """The search that has waited longest, if any was not checked since [before]."""
        with self._open() as db:
            row = db.execute(
                "SELECT id, body FROM queries WHERE checked_at IS NULL OR checked_at < ? ORDER BY checked_at LIMIT 1",
                (instant(before),),
            ).fetchone()
        return (row["id"], json.loads(row["body"])) if row else None

    def set_checked(self, query_id: str, at: datetime) -> None:
        with self._open() as db:
            db.execute("UPDATE queries SET checked_at = ? WHERE id = ?", (instant(at), query_id))

    # Routes from home, one lowest price a day

    def home(self) -> list[str] | None:
        """The airports the app looks for deals from; None when it never said."""
        value = self._meta("home")
        return json.loads(value) if value else None

    def set_home(self, airports: list[str]) -> None:
        self._set_meta("home", json.dumps(airports))

    def explored_at(self, origin: str) -> str | None:
        return self._meta(f"explored:{origin}")

    def set_explored(self, origin: str, at: datetime) -> None:
        self._set_meta(f"explored:{origin}", instant(at))

    def record_route_days(self, routes: list[list[dict]], day: date, now: datetime) -> None:
        """[routes] has the trips of each route and source, cheapest first. The day keeps its lowest price and the trips seen last."""
        with self._open() as db:
            db.executemany(
                "INSERT INTO route_prices (origin, destination, source, day, lowest, seen_at, body) "
                "VALUES (?, ?, ?, ?, ?, ?, ?) "
                "ON CONFLICT DO UPDATE SET lowest = MIN(lowest, excluded.lowest), seen_at = excluded.seen_at, "
                "body = excluded.body",
                [
                    (
                        trips[0]["origin"],
                        trips[0]["destination"],
                        trips[0]["sourceId"],
                        day.isoformat(),
                        trips[0]["price"],
                        instant(now),
                        json.dumps(trips),
                    )
                    for trips in routes
                ],
            )
            db.execute("DELETE FROM route_prices WHERE day < ?", ((day - KEEP_ROUTE_DAYS).isoformat(),))

    def route_days(
        self, origin: str, destination: str, since: date | None = None, source: str | None = None
    ) -> list[dict]:
        """The lowest price of each day, of one source or of all."""
        with self._open() as db:
            rows = db.execute(
                "SELECT day, MIN(lowest) AS lowest FROM route_prices WHERE origin = ? AND destination = ? AND day >= ? "
                "AND (? IS NULL OR source = ?) GROUP BY day ORDER BY day",
                (origin, destination, since.isoformat() if since else "", source, source),
            )
            return [{"date": row["day"], "price": row["lowest"]} for row in rows]

    def current_trips(self, origins: list[str]) -> list[tuple[str, list[dict]]]:
        """What the last check of each origin found: the trips of each route and source, cheapest first, with the time."""
        with self._open() as db:
            found = []
            for origin in origins:
                last = "(SELECT MAX(seen_at) FROM route_prices WHERE origin = ?)"
                rows = db.execute(
                    f"SELECT seen_at, body FROM route_prices WHERE origin = ? AND seen_at = {last}", (origin, origin)
                )
                found += [(row["seen_at"], json.loads(row["body"])) for row in rows]
        return found

    def _meta(self, name: str) -> str | None:
        with self._open() as db:
            row = db.execute("SELECT value FROM meta WHERE name = ?", (name,)).fetchone()
        return row["value"] if row else None

    def _set_meta(self, name: str, value: str) -> None:
        with self._open() as db:
            db.execute("INSERT OR REPLACE INTO meta VALUES (?, ?)", (name, value))

    # Prices and runs

    def record(self, offers: list[dict], run: dict | None, now: datetime) -> None:
        with self._open() as db:
            for offer in offers:
                flight = "|".join(
                    str(offer[name])
                    for name in ("sourceId", "airline", "origin", "destination", "departDate", "returnDate")
                )
                if offer.get("returnFrom") or offer.get("returnTo"):
                    flight += f"|{offer.get('returnFrom')}|{offer.get('returnTo')}"
                if offer.get("tickets"):
                    flight += "".join(f"|{t['airline']}-{t['origin']}-{t['destination']}" for t in offer["tickets"])
                last = db.execute(
                    "SELECT price, fetched_at FROM offers WHERE flight = ? ORDER BY id DESC LIMIT 1", (flight,)
                ).fetchone()
                if last and last["price"] == offer["price"] and last["fetched_at"] > instant(now - REPEAT_AFTER):
                    continue
                db.execute(
                    "INSERT INTO offers (flight, price, fetched_at, body) VALUES (?, ?, ?, ?)",
                    (flight, offer["price"], offer["fetchedAt"], json.dumps(offer)),
                )
            if run:
                db.execute(
                    "INSERT INTO runs (source_id, status, ran_at, body) VALUES (?, ?, ?, ?)",
                    (run["sourceId"], run["status"], run["ranAt"], json.dumps(run)),
                )
            db.execute("DELETE FROM offers WHERE fetched_at < ?", (instant(now - KEEP_OFFERS),))
            db.execute("DELETE FROM runs WHERE ran_at < ?", (instant(now - KEEP_RUNS),))

    def recent_runs(self, source_id: str, limit: int = 10) -> list[dict]:
        with self._open() as db:
            rows = db.execute("SELECT body FROM runs WHERE source_id = ? ORDER BY id DESC LIMIT ?", (source_id, limit))
            return [json.loads(row["body"]) for row in rows]

    def changes(self, cursor: str | None) -> dict:
        offer_id, run_id = self._read_cursor(cursor)
        with self._open() as db:
            offers = db.execute("SELECT id, body FROM offers WHERE id > ? ORDER BY id LIMIT ?", (offer_id, PAGE)).fetchall()
            runs = db.execute("SELECT id, body FROM runs WHERE id > ? ORDER BY id LIMIT ?", (run_id, PAGE)).fetchall()
        next_offer = offers[-1]["id"] if offers else offer_id
        next_run = runs[-1]["id"] if runs else run_id
        return {
            "offers": [json.loads(row["body"]) for row in offers],
            "runs": [json.loads(row["body"]) for row in runs],
            "next": f"{self.instance}-{next_offer}-{next_run}",
            "hasMore": len(offers) == PAGE or len(runs) == PAGE,
        }

    def _read_cursor(self, cursor: str | None) -> tuple[int, int]:
        if cursor is None:
            return 0, 0
        parts = cursor.split("-")
        if len(parts) != 3 or not parts[1].isdecimal() or not parts[2].isdecimal():
            raise BadRequest("wrong cursor")
        return (int(parts[1]), int(parts[2])) if parts[0] == self.instance else (0, 0)

    # Paid requests

    def spend(self, source: str, day: date, total: int, daily: int) -> bool:
        """Counts one request, unless it would go over a limit. One statement, so two threads cannot both take the last."""
        with self._open() as db:
            counted = db.execute(
                "INSERT INTO spent (source, day, count) SELECT ?, ?, 1 "
                "WHERE (SELECT COALESCE(SUM(count), 0) FROM spent WHERE source = ?) < ? "
                "AND (SELECT COALESCE(SUM(count), 0) FROM spent WHERE source = ? AND day = ?) < ? "
                "ON CONFLICT (source, day) DO UPDATE SET count = count + 1",
                (source, day.isoformat(), source, total, source, day.isoformat(), daily),
            )
            return counted.rowcount == 1

    def spent(self, source: str, day: date) -> tuple[int, int]:
        """Requests ever and on [day]. Never deleted: the limit is for the whole life of the server."""
        with self._open() as db:
            row = db.execute(
                "SELECT COALESCE(SUM(count), 0) AS total, COALESCE(SUM(count) FILTER (WHERE day = ?), 0) AS today "
                "FROM spent WHERE source = ?",
                (day.isoformat(), source),
            ).fetchone()
        return row["total"], row["today"]

    def keep_answer(self, key: str, body: list, now: datetime) -> None:
        with self._open() as db:
            db.execute("INSERT OR REPLACE INTO answers VALUES (?, ?, ?)", (key, instant(now), json.dumps(body)))
            db.execute("DELETE FROM answers WHERE at < ?", (instant(now - KEEP_ANSWERS),))

    def kept_answer(self, key: str, since: datetime) -> list | None:
        with self._open() as db:
            row = db.execute("SELECT body FROM answers WHERE id = ? AND at >= ?", (key, instant(since))).fetchone()
        return json.loads(row["body"]) if row else None

    def kept_answers(self, keys: list[str], since: datetime) -> list[list]:
        """One look into the database for hundreds of keys, most of them unknown."""
        with self._open() as db:
            rows = db.execute(
                "SELECT body FROM answers WHERE at >= ? AND id IN (SELECT value FROM json_each(?))",
                (instant(since), json.dumps(keys)),
            ).fetchall()
        return [json.loads(row["body"]) for row in rows]

    # Stays: one price a day for a place, a day of arrival and a party; nothing else about places is kept for long

    def stay_block(self, source: str) -> str | None:
        """Since when a source refuses this server's key."""
        return self._meta(f"stays-blocked:{source}") or None

    def set_stay_block(self, source: str, at: datetime | None) -> None:
        self._set_meta(f"stays-blocked:{source}", instant(at) if at else "")

    def record_stays(self, prices: dict[str, float], check_in: str, party: str, day: date) -> None:
        """[prices] by place. The day keeps its last price. Prices of past stays are of no use."""
        with self._open() as db:
            stored = db.execute("SELECT value FROM meta WHERE name = 'stay-days'").fetchone()
            db.executemany(
                "INSERT OR REPLACE INTO stay_prices VALUES (?, ?, ?, ?, ?)",
                [(place, check_in, party, day.isoformat(), price) for place, price in prices.items()],
            )
            days = json.loads(stored["value"]) if stored else []
            if day.isoformat() not in days:
                db.execute(
                    "INSERT OR REPLACE INTO meta VALUES ('stay-days', ?)", (json.dumps([*days, day.isoformat()][-60:]),)
                )
                db.execute("DELETE FROM stay_prices WHERE check_in < ? AND check_in != ''", (day.isoformat(),))
                db.execute("DELETE FROM stay_prices WHERE day < ?", ((day - KEEP_ROUTE_DAYS).isoformat(),))
                db.execute("DELETE FROM stay_shelf WHERE check_in < ?", (day.isoformat(),))

    def stay_days(self) -> int:
        """On how many days prices of stays were collected, up to 60."""
        return len(json.loads(self._meta("stay-days") or "[]"))

    def stay_history(self, places: list[str], check_in: str, party: str) -> dict[str, list[dict]]:
        """The price of each day for each of [places]."""
        history: dict[str, list[dict]] = {}
        with self._open() as db:
            rows = db.execute(
                "SELECT place, day, price FROM stay_prices WHERE place IN (SELECT value FROM json_each(?)) "
                "AND check_in = ? AND party = ? ORDER BY day",
                (json.dumps(places), check_in, party),
            )
            for row in rows:
                history.setdefault(row["place"], []).append({"date": row["day"], "price": row["price"]})
        return history

    def put_on_shelf(self, area: str, party: str, check_in: str, body: dict, now: datetime) -> None:
        with self._open() as db:
            db.execute(
                "INSERT OR REPLACE INTO stay_shelf VALUES (?, ?, ?, ?, ?)",
                (area, party, check_in, instant(now), json.dumps(body)),
            )

    def shelf(self, party: str, since: date) -> list[dict]:
        """What the last look at each area and day of arrival found."""
        with self._open() as db:
            rows = db.execute(
                "SELECT * FROM stay_shelf WHERE party = ? AND check_in >= ? ORDER BY area, check_in",
                (party, since.isoformat()),
            ).fetchall()
        return [
            {"area": row["area"], "checkIn": row["check_in"], "checkedAt": row["checked_at"], **json.loads(row["body"])}
            for row in rows
        ]

    def shelf_times(self) -> dict[tuple[str, str, str], str]:
        with self._open() as db:
            rows = db.execute("SELECT area, party, check_in, checked_at FROM stay_shelf").fetchall()
        return {(row["area"], row["party"], row["check_in"]): row["checked_at"] for row in rows}

    def replace_stay_watches(self, watches: dict[str, dict]) -> None:
        """Keeps what is known about a watch that did not change."""
        texts = {id: canonical(body) for id, body in watches.items()}
        with self._open() as db:
            known = {row["id"]: row["body"] for row in db.execute("SELECT id, body FROM stay_watches")}
            gone = [(id,) for id, text in known.items() if texts.get(id) != text]
            db.executemany("DELETE FROM stay_watches WHERE id = ?", gone)
            db.executemany("INSERT OR IGNORE INTO stay_watches (id, body) VALUES (?, ?)", texts.items())

    def stay_watches(self) -> list[dict]:
        with self._open() as db:
            rows = db.execute("SELECT * FROM stay_watches ORDER BY id").fetchall()
        return [
            {
                "id": row["id"],
                "body": json.loads(row["body"]),
                "checkedAt": row["checked_at"],
                "answer": json.loads(row["answer"]) if row["answer"] else None,
            }
            for row in rows
        ]

    def answer_stay_watch(self, id: str, answer: dict, now: datetime) -> None:
        with self._open() as db:
            db.execute(
                "UPDATE stay_watches SET checked_at = ?, answer = ? WHERE id = ?", (instant(now), json.dumps(answer), id)
            )

    # Ideas

    def merge_ideas(self, ideas: list[dict]) -> list[dict]:
        """The phone decides about the text and removal, the server about the status and reply."""
        with self._open() as db:
            for idea in ideas:
                if not isinstance(idea, dict):
                    raise BadRequest("an idea must be an object")
                key, text, created = (idea.get(name) for name in ("id", "text", "createdAt"))
                if not all(isinstance(value, str) and value for value in (key, text, created)):
                    raise BadRequest("an idea needs id, text and createdAt")
                status, reply = idea.get("status") or "NEW", idea.get("reply")
                if len(key) > 64 or len(text) > MAX_IDEA or len(created) > 40 or status not in STATUSES:
                    raise BadRequest("an idea is too long or has an unknown status")
                # Status and reply count only for an idea answered on an earlier server.
                db.execute(
                    "INSERT INTO ideas (id, text, status, reply, created_at, deleted) VALUES (?, ?, ?, ?, ?, ?) "
                    "ON CONFLICT (id) DO UPDATE SET text = excluded.text, deleted = excluded.deleted",
                    (key, text, status, reply if isinstance(reply, str) else None, created, int(bool(idea.get("deleted")))),
                )
        return self.ideas()

    def ideas(self) -> list[dict]:
        with self._open() as db:
            rows = db.execute("SELECT * FROM ideas WHERE deleted = 0 ORDER BY created_at DESC").fetchall()
        return [
            {
                "id": row["id"],
                "text": row["text"],
                "status": row["status"],
                "reply": row["reply"],
                "createdAt": row["created_at"],
                "deleted": False,
            }
            for row in rows
        ]

    def answer_idea(self, id_prefix: str, status: str, reply: str | None) -> bool:
        """Sets the status and, when given, the reply. False unless the prefix fits exactly one idea."""
        if status not in STATUSES:
            raise BadRequest(f"status must be one of {', '.join(STATUSES)}")
        fitting = [idea["id"] for idea in self.ideas() if idea["id"].startswith(id_prefix)]
        if len(fitting) != 1:
            return False
        with self._open() as db:
            db.execute(
                "UPDATE ideas SET status = ?, reply = COALESCE(?, reply) WHERE id = ?", (status, reply, fitting[0])
            )
        return True
