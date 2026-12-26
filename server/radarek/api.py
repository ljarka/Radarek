"""The HTTP API that the app talks to. Described in API.md."""

import hmac
import logging

from flask import Flask, jsonify, request

from . import VERSION
from .model import IATA, BadRequest, SearchQuery, airports
from .scanner import Scanner
from .store import Store

log = logging.getLogger("radarek")
MAX_QUERIES = 200
MAX_IDEAS = 500
# Seconds. Long enough to save requests, short enough for any proxy on the way.
MAX_WAIT = 30


def create_app(store: Store, scanner: Scanner, token: str, all_sources: list) -> Flask:
    """[all_sources] also lists the sources that are off, so that the app can show them."""
    app = Flask(__name__)
    app.config["MAX_CONTENT_LENGTH"] = 1_000_000
    expected = f"Bearer {token}".encode()
    active = {source.id for source in (*scanner.sources, scanner.live) if source}

    @app.before_request
    def check_key():
        given = request.headers.get("Authorization", "").encode("utf-8", errors="replace")
        if not hmac.compare_digest(given, expected):
            return jsonify(error="wrong key"), 401
        return None

    @app.errorhandler(BadRequest)
    def bad_request(error):
        return jsonify(error=str(error)), 400

    @app.get("/v1/health")
    def health():
        sources = []
        for source in all_sources:
            runs = store.recent_runs(source.id, limit=1)
            sources.append(
                {
                    "id": source.id,
                    "name": source.name,
                    "trust": source.trust,
                    "enabled": source.id in active,
                    "lastStatus": runs[0]["status"] if runs else None,
                }
            )
        return jsonify(version=VERSION, sources=sources)

    @app.put("/v1/queries")
    def put_queries():
        accepted, rejected = [], []
        for index, query in enumerate(_list("queries", MAX_QUERIES)):
            try:
                SearchQuery.parse(query)
                accepted.append(query)
            except BadRequest as error:
                # One bad search must not stop the others.
                log.warning("Search %d refused: %s", index, error)
                rejected.append({"index": index, "error": str(error)})
        # Older apps do not send it; then the airports of the server stay.
        home = request.get_json(silent=True).get("home")
        if home is not None:
            store.set_home(airports(home))
        store.replace_queries(accepted)
        return jsonify(accepted=len(accepted), rejected=rejected)

    @app.post("/v1/search")
    def search():
        # Without `wait` the answer comes when it is ready: apps before 0.5.3 do not know how to ask again.
        wait = request.args.get("wait", type=int)
        body = request.get_json(silent=True)
        if not isinstance(body, dict):
            raise BadRequest("a search must be an object")
        answer = scanner.ask(body, None if wait is None else min(max(wait, 0), MAX_WAIT))
        return (jsonify(searching=True), 202) if answer is None else jsonify(answer)

    @app.get("/v1/changes")
    def changes():
        return jsonify(store.changes(request.args.get("after")))

    @app.get("/v1/deals")
    def deals():
        return jsonify(scanner.deals())

    @app.get("/v1/routes/<origin>/<destination>")
    def route(origin, destination):
        if not IATA.match(origin) or not IATA.match(destination):
            raise BadRequest("wrong airport")
        return jsonify(scanner.route(origin, destination))

    @app.post("/v1/ideas")
    def ideas():
        return jsonify(ideas=store.merge_ideas(_list("ideas", MAX_IDEAS)))

    return app


def _list(name: str, limit: int) -> list:
    body = request.get_json(silent=True)
    items = body.get(name) if isinstance(body, dict) else None
    if not isinstance(items, list) or len(items) > limit:
        raise BadRequest(f"expected a list of up to {limit} {name}")
    return items
