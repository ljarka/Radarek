import unittest
from datetime import UTC, date, datetime, timedelta

from tools.check_travelpayouts import collect, coming_months, report


def flight(airline, origin="WMI", back=None):
    return {"origin": "WAW", "origin_airport": origin, "destination_airport": "BGY", "airline": airline, "price": 99,
            "flight_number": "1", "departure_at": "2027-01-10T10:00:00+01:00", "return_at": back}


class TravelpayoutsCheck(unittest.TestCase):
    def answer(self, method, token, **params):
        if method == "get_latest_prices":
            return [{"found_at": (datetime.now(UTC) - timedelta(hours=30)).isoformat()}], None
        if params["origin"] == "BER":
            return [], "HTTP 500"
        if params["origin"] == "WAW" and params["one_way"] == "true":
            return [flight("W6", "WAW"), flight("FR", "WMI")], None
        return [], None

    def test_months_cross_the_year(self):
        self.assertEqual(["2026-12", "2027-01", "2027-02"], coming_months(date(2026, 12, 25)))

    def test_report_names_airlines_ages_and_problems_but_not_the_token(self):
        text = report(*collect("sekret", date(2026, 12, 25), ask=self.answer, pause=0))
        self.assertIn("Wizz Air (W6): 1 w jedną stronę", text)
        self.assertIn("Wizz Air: TAK, 1 lotów", text)
        self.assertIn("WMI:\n  Ryanair (FR)", text)
        self.assertIn("POZ: brak cen", text)
        self.assertIn("zwykle 30 h", text)
        self.assertIn("HTTP 500 (6x)", text)
        self.assertNotIn("sekret", text)


if __name__ == "__main__":
    unittest.main()
