"""The same shapes as in the app (`:core:model`). JSON names are the app's, so they are camelCase."""

import json
import re
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone

from .nearby import near

DAYS = ["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY"]
IATA = re.compile(r"^[A-Z]{3}$")
AIRLINE = re.compile(r"^[A-Z0-9]{2}$")

OK = "OK"
EMPTY = "EMPTY"
BLOCKED = "BLOCKED_403"
RATE_LIMITED = "RATE_LIMITED_429"
NETWORK_ERROR = "NETWORK_ERROR"
PARSE_ERROR = "PARSE_ERROR"

MAX_ORIGINS = 30
# All airports of the app fit, with room for more.
MAX_DESTINATIONS = 1000
MAX_MONTHS = 12
MAX_STAY = 365


class BadRequest(ValueError):
    """The app sent something that is not a search or an idea."""


def now_utc() -> datetime:
    return datetime.now(timezone.utc)


def instant(at: datetime) -> str:
    return at.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def add_months(day: date, months: int) -> date:
    """Like Java's plusMonths: 31 January plus one month is the last day of February."""
    index = day.year * 12 + day.month - 1 + months
    year, month = divmod(index, 12)
    next_first = date(year + (month == 11), (month + 1) % 12 + 1, 1)
    return date(year, month + 1, min(day.day, (next_first - timedelta(days=1)).day))


def months_between(first: date, last: date) -> list[date]:
    """The first days of all months from [first] to [last]."""
    months = [first.replace(day=1)]
    while add_months(months[-1], 1) <= last:
        months.append(add_months(months[-1], 1))
    return months


@dataclass(frozen=True)
class SearchQuery:
    origins: tuple[str, ...]
    destinations: tuple[str, ...] = ()
    months_ahead: int = 3
    exact_depart: date | None = None
    exact_return: date | None = None
    min_trip_days: int = 2
    max_trip_days: int = 5
    depart_weekdays: frozenset[str] = frozenset()
    return_weekdays: frozenset[str] = frozenset()
    depart_hours: tuple[int, int] = (0, 24)
    return_hours: tuple[int, int] = (0, 24)
    open_jaw: bool = False
    separate_tickets: bool = False
    direct_only: bool = True
    max_price: float | None = None
    passengers: int = 1
    airlines: frozenset[str] = frozenset()

    @staticmethod
    def parse(data) -> "SearchQuery":
        """Reads the app's JSON strictly: airports and dates end up in requests to airlines."""
        if not isinstance(data, dict):
            raise BadRequest("a search must be an object")
        try:
            query = SearchQuery(
                origins=_codes(data.get("origins"), IATA, MAX_ORIGINS),
                destinations=_codes(data.get("destinations") or [], IATA, MAX_DESTINATIONS),
                months_ahead=_within(data.get("monthsAhead", 3), 1, MAX_MONTHS),
                exact_depart=_date(data.get("exactDepart")),
                exact_return=_date(data.get("exactReturn")),
                min_trip_days=_within(data.get("minTripDays", 2), 0, MAX_STAY),
                max_trip_days=_within(data.get("maxTripDays", 5), 0, MAX_STAY),
                depart_weekdays=_days(data.get("departWeekdays")),
                return_weekdays=_days(data.get("returnWeekdays")),
                depart_hours=_hours(data.get("departHours")),
                return_hours=_hours(data.get("returnHours")),
                open_jaw=bool(data.get("openJaw", False)),
                separate_tickets=bool(data.get("separateTickets", False)),
                direct_only=bool(data.get("directOnly", True)),
                max_price=None if data.get("maxPricePln") is None else float(data["maxPricePln"]),
                passengers=_within(data.get("passengers", 1), 1, 9),
                airlines=frozenset(_codes(data.get("airlines") or [], AIRLINE, 20)),
            )
        except (TypeError, ValueError) as error:
            raise BadRequest(str(error)) from error
        if not query.origins:
            raise BadRequest("a search needs at least one origin")
        return query

    @property
    def trip_length(self) -> tuple[int, int]:
        if self.exact_depart and self.exact_return:
            days = (self.exact_return - self.exact_depart).days
            return days, days
        return self.min_trip_days, self.max_trip_days

    def depart_range(self, today: date) -> tuple[date, date]:
        if self.exact_depart:
            return self.exact_depart, self.exact_depart
        return today + timedelta(days=1), add_months(today, self.months_ahead)

    def matches(self, offer: dict, today: date) -> bool:
        """The twin of `SearchQuery.matches` in the app's `:core:domain`."""
        first, last = self.depart_range(today)
        depart = date.fromisoformat(offer["departDate"])
        back = _date(offer["returnDate"])
        shortest, longest = self.trip_length
        return (
            first <= depart <= last
            and offer["origin"] in self.origins
            and (not self.destinations or offer["destination"] in self.destinations)
            and (back is None or shortest <= (back - depart).days <= longest)
            and (not self.depart_weekdays or DAYS[depart.weekday()] in self.depart_weekdays)
            and (not self.return_weekdays or back is None or DAYS[back.weekday()] in self.return_weekdays)
            and _in_hours(offer["departTime"], self.depart_hours)
            and _in_hours(offer["returnTime"], self.return_hours)
            and self._fits_way_back(offer)
            and (not self.direct_only or offer["stops"] == 0)
            and (self.separate_tickets or not offer.get("tickets"))
            and (not self.airlines or _airlines(offer) <= self.airlines)
            and (self.max_price is None or offer["price"] <= self.max_price)
        )

    def _fits_way_back(self, offer: dict) -> bool:
        if not offer.get("returnFrom") and not offer.get("returnTo"):
            return True
        start, end = offer.get("returnFrom") or offer["destination"], offer.get("returnTo") or offer["origin"]
        close = start == offer["destination"] or start in near(offer["destination"]) or start in self.destinations
        return self.open_jaw and close and end in self.origins


def _airlines(offer: dict) -> set[str]:
    return {ticket["airline"] for ticket in offer.get("tickets") or [offer]}


def canonical(data: dict) -> str:
    return json.dumps(data, sort_keys=True, separators=(",", ":"))


def airports(values) -> list[str]:
    try:
        return list(dict.fromkeys(_codes(values, IATA, MAX_ORIGINS)))
    except ValueError as error:
        raise BadRequest(str(error)) from error


def _codes(values, pattern: re.Pattern, limit: int) -> tuple[str, ...]:
    if not isinstance(values, list) or len(values) > limit:
        raise ValueError("wrong list of codes")
    for value in values:
        if not isinstance(value, str) or not pattern.match(value):
            raise ValueError("wrong code")
    return tuple(values)


def _within(value, low: int, high: int) -> int:
    number = int(value)
    if not low <= number <= high:
        raise ValueError(f"{number} is outside {low}..{high}")
    return number


def _hours(value) -> tuple[int, int]:
    """From an hour until just before another; see `HourRange` in the app."""
    if value is None:
        return 0, 24
    if not isinstance(value, dict):
        raise ValueError("wrong hours")
    first = _within(value.get("from", 0), 0, 23)
    return first, _within(value.get("to", 24), first + 1, 24)


def _in_hours(time: str | None, hours: tuple[int, int]) -> bool:
    return time is None or hours[0] <= int(time[:2]) < hours[1]


def _date(value) -> date | None:
    return None if value is None else date.fromisoformat(value)


def _days(values) -> frozenset[str]:
    days = frozenset(values or [])
    if not days <= set(DAYS):
        raise ValueError("wrong weekday")
    return days
