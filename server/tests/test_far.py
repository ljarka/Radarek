import math
import re
import unittest
from datetime import date
from pathlib import Path

from radarek.combine import MAX_SLOW_REQUESTS_FAR, Combiner
from radarek.far import FAR
from radarek.model import SearchQuery
from radarek.sources.ryanair import Ryanair
from radarek.sources.travelpayouts import MAX_NAMED_REQUESTS, Travelpayouts

from .helpers import fixture

MODEL = Path(__file__).parents[2] / "core/model/src/main/kotlin/com/github/ljarka/radarek/core/model"
TODAY = date(2026, 12, 26)
# The search that took longer than the app waited: 15 airports and all of Japan.
JAPAN = SearchQuery(
    origins=("POZ", "WAW", "WMI", "BER", "KRK", "GDN", "KTW", "WRO", "RZE", "BZG", "SZZ", "LCJ", "LUZ", "RDO", "SZY"),
    destinations=("NRT", "HND", "KIX", "NGO", "FUK", "CTS", "OKA"),
    min_trip_days=2, max_trip_days=24, open_jaw=True, separate_tickets=True, direct_only=False,
)  # fmt: skip


def distance(one, other):
    (lat, lon), (lat2, lon2) = (tuple(map(math.radians, place)) for place in (one, other))
    half = math.sin((lat2 - lat) / 2) ** 2 + math.cos(lat) * math.cos(lat2) * math.sin((lon2 - lon) / 2) ** 2
    return 2 * 6371 * math.asin(math.sqrt(half))


class FarTest(unittest.TestCase):
    def test_the_list_agrees_with_the_app(self):
        text = (MODEL / "AirportPoints.kt").read_text()
        points = {code: (float(lat), float(lon)) for code, lat, lon in re.findall(r"\b([A-Z]{3}) (-?[\d.]+) (-?[\d.]+)", text)}
        self.assertEqual({code for code, point in points.items() if distance(points["WAW"], point) > 5500}, FAR)

    def test_a_search_of_far_places_stays_short(self):
        slow, quick = [], []
        ryanair = Ryanair(lambda url: slow.append(url) or fixture("ryanair/empty.json"), pause=lambda: None)
        empty = '{"success": true, "currency": "pln", "data": []}'
        cached = Travelpayouts("secret", get=lambda url, headers: quick.append(url) or empty, pause=lambda: None)
        self.assertFalse(ryanair.can_search(JAPAN))
        cached.search(JAPAN, TODAY)
        self.assertEqual(MAX_NAMED_REQUESTS, len(quick))
        self.assertFalse([url for url in quick if "destination=HND" in url], "Narita stands for all of Tokyo")
        Combiner(ryanair, cached).search(JAPAN, TODAY, [], set())
        self.assertLessEqual(len(slow), MAX_SLOW_REQUESTS_FAR)
        self.assertFalse([url for url in slow if "IataCode=NRT" in url])

    def test_near_places_are_still_asked_about(self):
        self.assertTrue(Ryanair().can_search(SearchQuery(origins=("WAW",), destinations=("NRT", "BCN"))))
        self.assertTrue(Ryanair().can_search(SearchQuery(origins=("WAW",))))
