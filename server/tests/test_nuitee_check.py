import io
import unittest
import urllib.error
from datetime import date
from unittest.mock import patch

from tools.check_nuitee import Refused, ask, collect, report, weekends

TODAY = date(2027, 1, 1)


def offer(hotel, amount):
    return {"hotelId": hotel, "roomTypes": [{"rates": [{"retailRate": {"total": [{"amount": amount, "currency": "PLN"}]}}]}]}


class NuiteeCheck(unittest.TestCase):
    def answer(self, path, key, body=None):
        if path == "/data/hotelTypes":
            return {"data": [{"id": 1, "name": "Hotel"}, {"id": 2, "name": "Guest house"}]}, None
        if path.startswith("/data/hotels"):
            if "49.299" not in path:
                return ({"data": []}, None) if "54.352" in path else (None, "HTTP 500")
            return {"data": [{"id": "a", "name": "Willa Przykładowa", "rating": 9.1, "hotelTypeId": 2, "city": "Zakopane"},
                             {"id": "b", "name": "Hotel Przykładowy", "rating": 8, "hotelTypeId": 1},
                             {"id": "c", "name": "Bez Oceny", "rating": 0}]}, None
        self.assertEqual(["a", "b", "c"], body["hotelIds"])
        if body["checkin"] == "2027-02-05":
            self.assertEqual("2027-02-07", body["checkout"])
            return {"data": [offer("a", 400), offer("b", 600)]}, None
        return None, "HTTP 500"

    def test_report_says_what_is_there_and_what_is_not_known(self):
        text = report(collect("sekret", TODAY, ask=self.answer, pause=0))
        self.assertIn("zapytań: 6", text)
        self.assertIn("Obiekty: 3\n  Po nazwie wygląda na pensjonat, willę, apartament itp.: 1", text)
        self.assertIn("Guest house 1", text)
        self.assertIn("Z oceną: 2, ocena od 8.5: 1", text)
        self.assertIn("2027-02-05, 2 noce, 2 osoby: cena w 2 z 3, w tym małych 1\n    za noc: od 200, zwykle 250 PLN", text)
        self.assertIn("Willa Przykładowa, Zakopane, ocena 9.1: 400 PLN za 2 noce", text)
        self.assertIn("cena w 0 z 3, w tym małych 0, część zapytań się nie udała", text)
        self.assertIn("--- Gdańsk ---\n  Obiekty: 0", text)
        self.assertIn("nie wiadomo, lista nie przyszła", text)
        self.assertNotIn("sekret", text)

    def test_the_stays_start_on_fridays(self):
        self.assertEqual([4, 4], [day.weekday() for day in weekends(date(2027, 1, 3))])

    def test_a_refused_key_stops_the_test(self):
        refusal = urllib.error.HTTPError("https://api.liteapi.travel", 401, "", {}, io.BytesIO(b"{}"))
        with patch("urllib.request.urlopen", side_effect=refusal), self.assertRaisesRegex(Refused, "odrzuciła"):
            ask("/data/hotels", "sekret")


if __name__ == "__main__":
    unittest.main()
