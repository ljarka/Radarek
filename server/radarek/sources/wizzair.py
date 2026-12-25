"""Wizz Air through a real browser that opens the airline's own booking page and reads the prices it loads.

EXPERIMENTAL and off by default. The page address and the answer's shape come from public descriptions
and were never confirmed on a live page (docs/SOURCES.md). It does not hide that it is automated and does
not work around a block: a refusal is recorded and the source rests. It needs exact dates and a named
destination, which is what a monitored favourite has, because each trip is one full page load.
"""

import json
from datetime import date, datetime

from ..model import BLOCKED, NETWORK_ERROR, PARSE_ERROR, RATE_LIMITED, SearchQuery
from .base import Found, Source, SourceError, make_offer

SEARCH_ANSWER = "/Api/search/search"
WAIT_MILLIS = 45_000


def load_with_browser(url: str) -> str:
    """Opens the page and returns the body of the search answer that the page itself asks for."""
    try:
        from playwright.sync_api import Error, TimeoutError, sync_playwright
    except ImportError as error:
        raise SourceError(NETWORK_ERROR, "Serwer nie ma przeglądarki: ustaw RADAREK_IMAGE=browser") from error

    try:
        with sync_playwright() as playwright:
            browser = playwright.chromium.launch()
            try:
                page = browser.new_page(locale="pl-PL")
                with page.expect_response(
                    lambda response: SEARCH_ANSWER.lower() in response.url.lower()
                    and response.request.method == "POST",
                    timeout=WAIT_MILLIS,
                ) as waiting:
                    opened = page.goto(url, wait_until="domcontentloaded", timeout=WAIT_MILLIS)
                    _refuse(opened.status if opened else 200)
                answer = waiting.value
                _refuse(answer.status)
                return answer.text()
            finally:
                browser.close()
    except TimeoutError as error:
        raise SourceError(NETWORK_ERROR, "Strona nie załadowała cen na czas") from error
    except Error as error:
        raise SourceError(NETWORK_ERROR, error.message.splitlines()[0]) from error


def _refuse(status: int) -> None:
    if status >= 400:
        kind = {403: BLOCKED, 429: RATE_LIMITED}.get(status, NETWORK_ERROR)
        raise SourceError(kind, f"HTTP {status}", status)


class WizzAir(Source):
    id = "wizzair"
    name = "Wizz Air"
    airlines = frozenset({"W6", "W4", "W9"})

    def __init__(self, load=load_with_browser):
        self.load = load

    def can_search(self, query: SearchQuery) -> bool:
        exact = query.exact_depart is not None and query.exact_return is not None
        return super().can_search(query) and exact and len(query.origins) * len(query.destinations) in range(1, 4)

    def collect(self, query: SearchQuery, today: date) -> Found:
        found = Found()
        for origin in query.origins:
            for destination in query.destinations:
                url = booking_url(origin, destination, query.exact_depart, query.exact_return, query.passengers)
                try:
                    found.offers += parse(self.load(url), origin, destination, url)
                except SourceError as error:
                    found.error = error
                    return found
        return found


def booking_url(origin: str, destination: str, depart: date, back: date | None, passengers: int) -> str:
    dates = f"{depart}/{back or 'null'}"
    return f"https://wizzair.com/pl-pl/booking/select-flight/{origin}/{destination}/{dates}/{passengers}/0/0/null"


def parse(body: str, origin: str, destination: str, url: str) -> list[dict]:
    """The cheapest flight each way as one trip; nothing when one way has no flights."""
    try:
        answer = json.loads(body)
        out = _cheapest(answer["outboundFlights"])
        back = _cheapest(answer["returnFlights"])
        if out is None or back is None:
            return []
        if out[2] != back[2]:
            raise ValueError("different currencies in one trip")
        return [make_offer("wizzair", "W6", origin, destination, out[1], back[1], out[0] + back[0], out[2], url)]
    except (KeyError, TypeError, ValueError) as error:
        raise SourceError(PARSE_ERROR, f"Unknown answer: {type(error).__name__} {error}") from error


def _cheapest(flights: list[dict]) -> tuple[float, datetime, str] | None:
    """Price for everyone, not for members of the airline's discount club (`wdc`)."""
    fares = [
        (float(fare["basePrice"]["amount"]), datetime.fromisoformat(flight["departureDateTime"]), fare["basePrice"]["currencyCode"])
        for flight in flights
        for fare in flight["fares"]
        if not fare["wdc"]
    ]
    return min(fares, key=lambda fare: fare[0], default=None)
