"""Exceptionally cheap trips, found without a watch rule, and the price history of a route.

Every route is checked with the same question (`exploring`), so that its prices can be compared day by day.
"""

from datetime import datetime, timedelta
from statistics import median

from .model import SearchQuery

HOME = ("POZ", "WAW", "WMI", "BER")

# With fewer days nobody can say what is usual on a route.
ENOUGH_DAYS = 7
BELOW_USUAL = 0.7
LOWEST_YET = 0.9
USUAL_FROM = timedelta(days=60)
FRESH = timedelta(hours=24)
MAX_COMPARED = 3
MAX_CHEAPEST = 5


def exploring(origin: str) -> SearchQuery:
    """Anywhere in the next three months for 2 to 7 days. Changing it makes old prices incomparable."""
    return SearchQuery(origins=(origin,), months_ahead=3, min_trip_days=2, max_trip_days=7)


def usual_price(days: list[dict]) -> float | None:
    """The median of the lowest prices of the days, once there are enough of them."""
    return median(day["price"] for day in days) if len(days) >= ENOUGH_DAYS else None


def judge(offer: dict, earlier: list[dict]) -> dict | None:
    """A deal, when [offer] is clearly cheaper than on the [earlier] days."""
    usual = usual_price(earlier)
    if usual is None:
        return None
    price = offer["price"]
    if price <= usual * BELOW_USUAL:
        reason = "BELOW_USUAL"
    elif price <= usual * LOWEST_YET and price < min(day["price"] for day in earlier):
        reason = "LOWEST_YET"
    else:
        return None
    return _deal(offer, reason, usual, len(earlier))


def find(current: list[dict], history, today: str) -> dict:
    """[current] are the cheapest trips now, one per route and source; [history] gives the days of such a trip.

    Each source is compared with itself: a new airline that is always cheaper is not a deal.
    """
    current = _one_per(sorted(current, key=lambda offer: offer["price"]), "origin", "destination")
    sure, new_routes = [], []
    for offer in current:
        earlier = [day for day in history(offer) if day["date"] < today]
        deal = judge(offer, earlier)
        if deal:
            sure.append(deal)
        elif len(earlier) < ENOUGH_DAYS:
            new_routes.append(_deal(offer, "AMONG_CHEAPEST", None, len(earlier)))
    sure = _one_per_destination(sorted(sure, key=lambda deal: deal["offer"]["price"] / deal["usualPrice"]))
    known = {deal["offer"]["destination"] for deal in sure}
    # Cheap only next to other destinations: at most a few, and only from the cheapest tenth.
    bottom = {id(offer) for offer in current[: max(1, len(current) // 10)]}
    compared = [
        deal
        for deal in _one_per_destination(new_routes)
        if id(deal["offer"]) in bottom and deal["offer"]["destination"] not in known
    ]
    cheapest = _one_per_destination([_deal(offer, "", None, 0) for offer in current])
    return {
        "deals": sure + compared[:MAX_COMPARED],
        "cheapest": [deal["offer"] for deal in cheapest[:MAX_CHEAPEST]],
        "destinations": len({offer["destination"] for offer in current}),
    }


def is_fresh(seen_at: str, now: datetime) -> bool:
    return datetime.fromisoformat(seen_at) > now - FRESH


def _deal(offer: dict, reason: str, usual: float | None, days: int) -> dict:
    return {"offer": offer, "reason": reason, "usualPrice": usual, "daysSeen": days}


def _one_per(offers: list[dict], *names: str) -> list[dict]:
    first = {}
    for offer in offers:
        first.setdefault(tuple(offer[name] for name in names), offer)
    return list(first.values())


def _one_per_destination(deals: list[dict]) -> list[dict]:
    first = {}
    for deal in deals:
        first.setdefault(deal["offer"]["destination"], deal)
    return list(first.values())
