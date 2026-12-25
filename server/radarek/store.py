"""Everything the server remembers, in one SQLite file."""

import hashlib
import json
import secrets
import sqlite3
from contextlib import contextmanager
from datetime import datetime, timedelta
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

# An unchanged price is written again only after this time, so that the history stays small.
REPEAT_AFTER = timedelta(hours=12)


class Store:
    def __init__(self, file: Path):
        self.file = file
        file.parent.mkdir(parents=True, exist_ok=True)
        with self._open() as db:
            db.execute("PRAGMA journal_mode=WAL")
            db.executescript(SCHEMA)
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
        texts = {hashlib.sha256(text.encode()).hexdigest(): text for text in map(canonical, bodies)}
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

    # Prices and runs

    def record(self, offers: list[dict], run: dict, now: datetime) -> None:
        with self._open() as db:
            for offer in offers:
                flight = "|".join(
                    str(offer[name])
                    for name in ("sourceId", "airline", "origin", "destination", "departDate", "returnDate")
                )
                if offer.get("returnFrom") or offer.get("returnTo"):
                    flight += f"|{offer.get('returnFrom')}|{offer.get('returnTo')}"
                last = db.execute(
                    "SELECT price, fetched_at FROM offers WHERE flight = ? ORDER BY id DESC LIMIT 1", (flight,)
                ).fetchone()
                if last and last["price"] == offer["price"] and last["fetched_at"] > instant(now - REPEAT_AFTER):
                    continue
                db.execute(
                    "INSERT INTO offers (flight, price, fetched_at, body) VALUES (?, ?, ?, ?)",
                    (flight, offer["price"], offer["fetchedAt"], json.dumps(offer)),
                )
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
