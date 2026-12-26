import json
import tempfile
import unittest
import unittest.mock
from dataclasses import replace
from datetime import date
from pathlib import Path

from radarek.__main__ import ask_for_travelpayouts
from radarek.config import Config
from radarek.model import SearchQuery
from radarek.sources.base import SourceError
from radarek.sources.travelpayouts import MAX_NAMED_REQUESTS, RYANAIR_GROUP, Travelpayouts

from .helpers import fixture

TODAY = date(2026, 12, 25)
QUERY = SearchQuery(origins=("WAW",), months_ahead=1, min_trip_days=3, max_trip_days=3)


def aviasales(answer, skip=RYANAIR_GROUP):
    asked = []

    def get(url, headers):
        asked.append((url, headers))
        if isinstance(answer, Exception):
            raise answer
        return answer

    return Travelpayouts("secret", skip, get, pause=lambda: None), asked


class TravelpayoutsTest(unittest.TestCase):
    def test_reads_trips_with_the_day_the_price_was_found(self):
        source, asked = aviasales(fixture("aviasales/round_trips.json"))
        offers, run = source.search(QUERY, TODAY)
        self.assertEqual("OK", run["status"])
        self.assertEqual(
            [("W6", "BLQ", 182.0, "2026-12-24"), ("LO", "BCN", 410.0, None)],
            [tuple(offer[name] for name in ("airline", "destination", "price", "foundOn")) for offer in offers],
        )
        self.assertEqual(("06:10", "21:00", 0), tuple(offers[0][name] for name in ("departTime", "returnTime", "stops")))
        self.assertIn("wizzair.com/pl-pl/booking/select-flight/WAW/BLQ/2027-01-14/2027-01-17/1", offers[0]["bookingUrl"])
        self.assertTrue(offers[1]["bookingUrl"].startswith("https://www.aviasales.com/search/WAW"))
        self.assertEqual(2, len(asked))
        self.assertIn("departure_at=2027-01&one_way=false&direct=true", asked[1][0])

    def test_the_token_is_only_in_the_header(self):
        source, asked = aviasales(fixture("aviasales/round_trips.json"))
        source.search(QUERY, TODAY)
        self.assertEqual({"X-Access-Token": "secret"}, asked[0][1])
        self.assertNotIn("secret", asked[0][0])

    def test_leaves_ryanair_to_the_live_source(self):
        with_ryanair = aviasales(fixture("aviasales/round_trips.json"), skip=frozenset())[0].search(QUERY, TODAY)[0]
        self.assertIn("FR", [offer["airline"] for offer in with_ryanair])

    def test_covers_any_airline(self):
        source, _ = aviasales(fixture("aviasales/round_trips.json"))
        query = replace(QUERY, airlines=frozenset({"W6"}))
        self.assertTrue(source.can_search(query))
        self.assertEqual(["W6"], [offer["airline"] for offer in source.search(query, TODAY)[0]])

    def test_exact_dates_are_asked_for_exactly(self):
        source, asked = aviasales(fixture("aviasales/round_trips.json"))
        exact = replace(QUERY, destinations=("BLQ",), exact_depart=date(2027, 1, 14), exact_return=date(2027, 1, 17))
        self.assertEqual(1, len(source.search(exact, TODAY)[0]))
        self.assertIn("destination=BLQ&departure_at=2027-01-14&return_at=2027-01-17", asked[0][0])

    def test_far_places_are_asked_for_by_name(self):
        source, asked = aviasales(fixture("aviasales/round_trips.json"))
        places = ("BCN", "SYD", "MEL", "AKL", "PER")
        far = replace(QUERY, origins=("WAW", "WMI"), destinations=places, direct_only=False)
        source.search(far, TODAY)
        named = [url for url, _ in asked if "destination=" in url]
        # The cheapest trips have brought Barcelona already, and Modlin is the same city as Chopin.
        self.assertEqual({"SYD", "MEL", "AKL", "PER"}, {url.split("destination=")[1][:3] for url in named})
        self.assertTrue(all("origin=WAW" in url and "direct=false" in url for url in named))
        self.assertEqual(8, len(named))

        source, asked = aviasales(fixture("aviasales/round_trips.json"))
        source.search(replace(far, direct_only=True), TODAY)
        self.assertFalse([url for url, _ in asked if "destination=" in url])

    def test_a_whole_continent_does_not_take_forever(self):
        source, asked = aviasales(fixture("aviasales/round_trips.json"))
        many = tuple(f"X{a}{b}" for a in "ABCDEFGHIJ" for b in "ABCDEFGHIJ")
        source.search(replace(QUERY, destinations=many, direct_only=False), TODAY)
        self.assertEqual(MAX_NAMED_REQUESTS + 2, len(asked))

    def test_problems_are_told_apart(self):
        rows = json.loads(fixture("aviasales/round_trips.json"))
        changed = json.dumps({**rows, "data": [{"cost": 1}]})
        foreign = json.dumps({**rows, "currency": "rub"})
        for answer in (changed, foreign, "<html>", "[]", '{"success": false, "error": "x"}'):
            self.assertEqual(("PARSE_ERROR", 0), self.outcome(answer))
        self.assertEqual(("EMPTY", 0), self.outcome(json.dumps({**rows, "data": []})))
        self.assertEqual(("BLOCKED_403", 401), self.outcome(SourceError("NETWORK_ERROR", "HTTP 401", 401)))

    def outcome(self, answer):
        run = aviasales(answer)[0].search(QUERY, TODAY)[1]
        return run["status"], run["httpCode"] or 0

    def test_a_working_token_is_saved_and_a_wrong_one_is_not(self):
        with tempfile.TemporaryDirectory() as directory:
            config = Config.from_env({"RADAREK_DATA": directory})
            for typed, answer, saved in (
                ("wrong token!", None, None),
                ("wrong", SourceError("NETWORK_ERROR", "HTTP 401", 401), None),
                ("good", fixture("aviasales/one_way.json"), "good"),
            ):
                source = aviasales(answer)[0]
                with (
                    unittest.mock.patch("getpass.getpass", return_value=typed),
                    unittest.mock.patch("radarek.sources.travelpayouts.Travelpayouts", return_value=source),
                    unittest.mock.patch("builtins.print"),
                ):
                    self.assertEqual(saved is None, ask_for_travelpayouts(config) is not None)
                self.assertEqual(saved, config.travelpayouts_token())
            self.assertEqual(0o600, (Path(directory) / "travelpayouts").stat().st_mode & 0o777)


if __name__ == "__main__":
    unittest.main()
