import io
import unittest
import urllib.error
from datetime import UTC, date, datetime, timedelta
from unittest.mock import patch

from tools.check_ignav import Refused, ask, collect, report


def part(airline, origin, destination):
    return {"marketing_carrier_code": airline, "marketing_carrier_name": f"Linia {airline}", "flight_number": "1",
            "departure_airport": origin, "arrival_airport": destination, "departure_time_local": "2027-01-25T10:00:00"}


def fare(amount, *parts, back=None):
    found = {"price": {"amount": amount, "currency": "PLN", "status": "verified"},
             "outbound": {"segments": list(parts), "duration_minutes": 1500}}
    return found | ({"inbound": {"segments": back, "duration_minutes": 1560}} if back else {})


class IgnavCheck(unittest.TestCase):
    def answer(self, method, key, **body):
        self.assertEqual("PL", body["market"])
        found = {"observed_at": (datetime.now(UTC) - timedelta(minutes=12)).isoformat(), "itineraries": []}
        if method == "cheapest-dates":
            return {"dates": [{"departure_date": "2027-01-26", "price": {"amount": 80, "currency": "PLN"}},
                              {"departure_date": "2027-01-27", "price": None}]}, None
        if method == "round-trip" and body["origin"] == "POZ":
            found["itineraries"] = [fare(4000, part("LO", "POZ", "WAW"), part("QR", "WAW", "SYD"),
                                         back=[part("QR", "SYD", "POZ")])]
        if body["origin"] == "BER":
            return None, "HTTP 424 unable_to_complete_request"
        if (body["origin"], body["destination"]) == ("WAW", "LON"):
            link_only = {"price": {"amount": 0, "currency": "PLN"}, "outbound": {"segments": []}}
            found["itineraries"] = [fare(99, part("W6", "WAW", "LTN")), fare(300, part("LO", "WAW", "LHR")), link_only]
        return found, None

    def test_report_answers_every_question_but_does_not_show_the_key(self):
        text = report(collect("sekret", date(2026, 12, 26), ask=self.answer, pause=0))
        self.assertIn("zapytań: 45", text)
        self.assertIn("WAW: linii 2\n    Linia W6 (W6): lotów 2\n    Linia LO (LO): lotów 2", text)
        self.assertIn("Wizz Air: JEST, lotów 2, z WAW", text)
        self.assertIn("WAW-LTN 2027-01-25 10:00 W61 99 PLN", text)
        self.assertIn("Ryanair: nie widać na tych trasach", text)
        self.assertIn("ceny na 1 dni, najtaniej 2027-01-26 za 80 PLN", text)
        self.assertIn("POZ-SYD: ofert 1, najtaniej 4000 PLN, Linia LO, Linia QR, przesiadki 1/0, godziny podróży 25/26", text)
        self.assertIn("WAW-GRU: brak ofert", text)
        self.assertIn("zwykle 12 min", text)
        self.assertIn("HTTP 424 unable_to_complete_request (15x)", text)
        self.assertNotIn("sekret", text)

    def test_no_answers_say_nothing_about_airlines(self):
        text = report(collect("sekret", date(2026, 12, 26), ask=lambda *_, **__: (None, "HTTP 500"), pause=0))
        self.assertIn("LOT: nie wiadomo", text)

    def test_an_unconfirmed_address_stops_the_test(self):
        refusal = urllib.error.HTTPError("https://ignav.com", 403, "", {},
                                         io.BytesIO(b'{"error": {"code": "email_not_verified"}}'))
        with patch("urllib.request.urlopen", side_effect=refusal), self.assertRaisesRegex(Refused, "potwierdź"):
            ask("one-way", "sekret")


if __name__ == "__main__":
    unittest.main()
