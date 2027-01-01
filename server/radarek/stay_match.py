"""Whether places of two sources are the same one. When in doubt they are not: a wrong history is worse than none."""

import re
import unicodedata

from .stays import distance_km

SAME_KM = 0.25
SAME_WORDS = 0.6
# They say what a place is, not which one.
COMMON = set(
    "apartament apartamenty apartamentow apartment apartments apart b bb bed breakfast by centrum chata dom domek domki "
    "goscinne goscinny guest hostel hotel house i in na noclegi noclegowe obiekt of pensjonat pod pokoje pokoj przy "
    "resort rooms spa studio the u ul villa w willa with z zajazd".split()
)
# A hotel and flats of the same name are often next to each other.
TYPES = {"hotel": "hotel", "hostel": "hostel", "apart": "apart", "domek": "house", "domki": "house"}


def _words(text: str) -> list[str]:
    plain = unicodedata.normalize("NFKD", text.lower().replace("ł", "l"))
    return re.findall(r"[a-z]+|[0-9]+", "".join(sign for sign in plain if not unicodedata.combining(sign)))


def _type(words: list[str]) -> set[str]:
    return {name for word in words for start, name in TYPES.items() if word.startswith(start)}


def _likeness(one: dict, other: dict) -> float:
    """From 0 to 1, how much of the two names is shared."""
    first, second = _words(one["name"]), _words(other["name"])
    if [word for word in first if word.isdigit()] != [word for word in second if word.isdigit()]:
        return 0  # Flat 12 is not flat 14.
    if _type(first) and _type(second) and not _type(first) & _type(second):
        return 0
    town = {*_words(one["place"]), *_words(other["place"])}
    mine, theirs = ({word for word in words if not word.isdigit()} - COMMON - town for words in (first, second))
    if not mine or not theirs:
        # Only common words are left, so the whole names must be the same.
        return float(sorted(first) == sorted(second))
    return len(mine & theirs) / len(mine | theirs)


def same_place(stay: dict, others: list[dict]) -> dict | None:
    """The one of [others] that is surely [stay]; None also when two of them could be."""
    alike = sorted(
        ((_likeness(stay, other), other) for other in others if distance_km(stay, other) <= SAME_KM),
        key=lambda pair: -pair[0],
    )
    sure = [pair for pair in alike if pair[0] >= SAME_WORDS]
    if not sure or len(sure) > 1 and sure[0][0] == sure[1][0]:
        return None
    return sure[0][1]
