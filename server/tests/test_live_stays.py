import json
import tempfile
import unittest
from pathlib import Path
from unittest import mock

from radarek import __main__ as commands
from radarek.api import create_app
from radarek.config import HISTORY, SEARCH, Config, StayService
from radarek.model import BLOCKED, NETWORK_ERROR, now_utc
from radarek.rates import Rates
from radarek.scanner import Scanner
from radarek.sources.base import SourceError
from radarek.sources.live_stays import AMENITIES, KINDS, LiveStays, named
from radarek.stay_match import same_place
from radarek.stay_scan import StayScanner
from radarek.stays import Party, Stays
from radarek.store import Store

from .test_stays import FRIDAY, NBP, TATRY, Village, stay

SERVICE = StayService("Żywe", "https://live.example/v3", "secret-key")
PARTY = Party(FRIDAY, 2, 2)
BODY = {"areas": ["tatry"], "checkIn": FRIDAY.isoformat(), "nights": 2, "adults": 2}


class Service:
    """Answers in the shape of the documentation. Nothing here was recorded."""

    error = None
    name = "Willa a0"

    def __init__(self):
        self.asked = []

    def __call__(self, url, headers, body=None):
        self.asked.append((url, json.loads(body) if body else None))
        if self.error:
            raise self.error
        path = url.removeprefix(SERVICE.api).partition("?")[0]
        if path == "/hotels/rates":
            rows = [self._rates(id) for id in json.loads(body)["hotelIds"] if id != "lp3"]
            return json.dumps({"data": rows}) if rows else ""
        return json.dumps({"data": {
            "/data/hotelTypes": [{"id": 204, "name": "Hotels"}, {"id": 219, "name": "Guest houses"}],
            "/data/facilities": [{"facility_id": 2, "facility": "Parking"}, {"facility_id": 9, "facility": "Pets not allowed"}],
            "/data/hotels": [self._place(n) for n in range(1, 4)] + [{"id": "lp9", "name": "Bez położenia"}],
            "/data/hotel": self._place(1) | {"latitude": None, "location": {"latitude": TATRY[0], "longitude": TATRY[1]},
                                             "hotelImages": [{"url": "https://photos.example/1.jpg"}, {"url": "http://x"}]},
        }[path]})  # fmt: skip

    def _place(self, n):
        return {"id": f"lp{n}", "name": self.name if n == 1 else f"Dom {n}", "city": "Zakopane", "latitude": TATRY[0],
                "longitude": TATRY[1], "rating": 9.3, "reviewCount": 40, "hotelTypeId": 204, "facilityIds": [2, 9]}  # fmt: skip

    def _rates(self, id):
        def rate(amount, board, tag):
            return {"retailRate": {"total": [{"amount": amount, "currency": "PLN"}]}, "boardType": board,
                    "cancellationPolicies": {"refundableTag": tag}}  # fmt: skip

        return {"hotelId": id, "roomTypes": [
            {"rates": [rate(500, "RO", "NRFN"), rate(620.5, "BI", "RFN")]}, {"rates": [rate(480, "RO", "NRFN")]},
        ]}  # fmt: skip


class LiveStaysTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.directory = Path(directory.name)
        self.store = Store(self.directory / "radarek.db")
        self.service, self.village = Service(), Village()
        self.live = LiveStays(SERVICE, self.service, Rates(lambda: NBP), pause=0)
        self.scanner = StayScanner(Stays([self.village], self.store, self.live))
        app = create_app(self.store, Scanner(self.store, [], 3), "secret", [], self.scanner)
        self.http = app.test_client()
        self.http.environ_base["HTTP_AUTHORIZATION"] = "Bearer secret"

    def search(self):
        return self.http.post("/v1/stays/search", json=BODY).json

    def place(self, id):
        return self.http.post(f"/v1/stays/places/{id}", json={"checkIn": FRIDAY.isoformat()}).json

    def database(self):
        return b"".join(file.read_bytes() for file in self.directory.iterdir())

    def test_search_uses_live_prices_and_stores_none(self):
        found = self.search()
        self.assertEqual(("Żywe", False, None), (found["source"]["name"], found["source"]["history"], found["instead"]))
        self.assertEqual(["live-lp1", "live-lp2"], sorted(one["id"] for one in found["stays"]))
        one = found["stays"][0]
        self.assertEqual(stay().keys(), one.keys())
        self.assertEqual((480.0, 240.0, 4.65, "HOTEL", ["PARKING"], "tatry", "Żywe"),
                         (one["total"], one["perNight"], one["rating"], one["kind"], one["amenities"], one["area"], one["site"]))  # fmt: skip
        self.assertEqual(0, self.village.asked)
        self.assertNotIn(b"live-lp", self.database())
        self.assertNotIn(SERVICE.key, json.dumps(found) + "".join(url for url, _ in self.service.asked))

    def test_the_other_source_stands_in(self):
        for error, status in ((SourceError(NETWORK_ERROR, "HTTP 500", 500), NETWORK_ERROR), (SourceError(BLOCKED, "HTTP 401", 401), BLOCKED)):
            self.service.error = error
            self.scanner.stays.kept.clear()
            found = self.search()
            self.assertEqual(("Village", "Żywe", status, None),
                             (found["source"]["name"], found["instead"]["name"], found["instead"]["status"], found["error"]))  # fmt: skip
            self.assertEqual(7, len(found["stays"]))
        asked, self.service.error = len(self.service.asked), None
        self.scanner.stays.kept.clear()
        self.assertEqual(BLOCKED, self.search()["instead"]["status"])
        self.assertEqual(asked, len(self.service.asked), "a refused key is not used again")
        self.assertEqual("OK", self.http.get("/v1/stays/deals").json["source"]["status"])

    def test_the_same_place_brings_its_history(self):
        self.scanner._look("tatry", PARTY, now_utc())
        found = self.place("live-lp1")
        self.assertEqual(("live-lp1", 240.0), (found["stay"]["id"], found["stay"]["perNight"]))
        self.assertEqual(("a0", 200.0), (found["twin"]["stay"]["id"], found["twin"]["stay"]["perNight"]))
        self.assertEqual([200.0], [day["price"] for day in found["history"]])
        self.assertEqual({"Żywe"}, {offer["site"] for offer in found["offers"]})
        self.assertEqual([480.0, 620.5], [offer["total"] for offer in found["offers"]])
        self.assertEqual(["https://photos.example/1.jpg"], found["photos"])
        self.assertNotIn(b"live-lp", self.database())

    def test_an_unsure_place_has_no_history(self):
        self.service.name = "Willa Zupełnie Inna"
        found = self.place("live-lp1")
        self.assertEqual((None, None, []), (found["twin"]["stay"], found["twin"]["error"], found["history"]))
        self.village.error = SourceError(NETWORK_ERROR, "HTTP 500", 500)
        found = self.place("live-lp1")
        self.assertEqual((240.0, NETWORK_ERROR), (found["stay"]["perNight"], found["twin"]["error"]["status"]))

    def test_a_live_place_cannot_be_watched(self):
        watch = {"id": "p", "kind": "PLACE", "placeId": "live-lp1", "checkIn": FRIDAY.isoformat()}
        self.assertEqual(0, self.http.put("/v1/stays/watches", json={"watches": [watch]}).json["accepted"])

    def test_what_it_does_not_understand_is_an_error(self):
        for answer in ("<html>", "[]", '{"data": [{"hotelId": "lp1", "roomTypes": [{"rates": [{}]}]}]}', '{"data": 5}'):
            live = LiveStays(SERVICE, lambda *_, answer=answer: answer, Rates(lambda: NBP), pause=0)
            with self.assertRaises(SourceError):
                live._offers(["lp1"], PARTY, 1)
        self.assertFalse(self.live.owns("live-../keys"))

    def test_kinds_and_amenities(self):
        kinds = {"Hostels": "HOSTEL", "Hotels": "HOTEL", "Aparthotels": "APARTMENT", "Guest houses": "GUESTHOUSE", "Campsites": "OTHER",
                 "Bed and breakfasts": "GUESTHOUSE", "Farm stays": "FARM", "Holiday homes": "HOUSE", "Villas": "HOUSE"}  # fmt: skip
        self.assertEqual(kinds, {name: named(name, KINDS) for name in kinds})
        amenities = {"Outdoor pool": "POOL", "Pool table": None, "No parking available": None, "Free WiFi": "WIFI",
                     "Pets allowed": "PETS", "Kitchenette": "KITCHEN", "Spa and wellness centre": "SPA", "Carpeted": None}  # fmt: skip
        self.assertEqual(amenities, {name: named(name, AMENITIES) for name in amenities})


class SamePlaceTest(unittest.TestCase):
    def found(self, name, *others, at=TATRY):
        return same_place(stay() | {"name": name}, [stay(f"{n}", at=at) | {"name": other} for n, other in enumerate(others)])

    def test_sure(self):
        for one, other in (("Osada Groń", "Osada Gron Zakopane"), ("Hotel Nosalowy Park", "Nosalowy Park Hotel & Spa"),
                           ("Willa Zakopane", "Willa Zakopane"), ("Apartament Widokowy 12", "Apartamenty Widokowy 12")):  # fmt: skip
            self.assertIsNotNone(self.found(one, other), one)

    def test_unsure(self):
        for one, other in (("Apartament Widokowy 12", "Apartament Widokowy 14"), ("Hotel Giewont", "Apartamenty Giewont"),
                           ("Willa Zakopane", "Pensjonat Zakopane"), ("Sun & Snow Nosal", "Sun & Snow Krupówki Centrum")):  # fmt: skip
            self.assertIsNone(self.found(one, other), one)
        self.assertIsNone(self.found("Osada Groń", "Osada Groń", "Groń Osada"), "two equally good ones")
        self.assertIsNone(self.found("Osada Groń", "Osada Groń", at=(TATRY[0] + 0.01, TATRY[1])), "a kilometre away")


class SettingsTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.config = Config.from_env({"RADAREK_DATA": directory.name})
        self.enterContext(mock.patch("radarek.sources.history_stays.new_key", lambda api: f"new for {api}"))
        self.enterContext(mock.patch("radarek.sources.history_stays.HistoryStays.in_box", lambda *_: [1]))
        self.enterContext(mock.patch("radarek.sources.live_stays.LiveStays.check", lambda _: 3))
        self.enterContext(mock.patch("builtins.print"))
        self.typed = self.enterContext(mock.patch("getpass.getpass", return_value="typed"))

    def test_both_services_are_kept_on_the_server_only(self):
        self.assertIsNotNone(commands.turn_on_stays(self.config, None, None))
        self.assertIsNotNone(commands.turn_on_stays(self.config, "http://a", None))
        self.assertEqual({}, self.config.stay_services())
        self.assertIsNone(commands.turn_on_stays(self.config, "Dawne=https://a.example/v1/", "Żywe = https://b.example"))
        history = StayService("Dawne", "https://a.example/v1", "new for https://a.example/v1")
        self.assertEqual({HISTORY: history, SEARCH: StayService("Żywe", "https://b.example", "typed")}, self.config.stay_services())
        self.assertEqual(0o600, self.config.stays_file.stat().st_mode & 0o777)
        self.assertIsNone(commands.turn_on_stays(self.config, None, None))
        self.assertEqual(history, self.config.stay_services()[HISTORY])

    def test_without_a_key_only_the_history_is_on(self):
        self.typed.return_value = ""
        self.assertIsNone(commands.turn_on_stays(self.config, "Dawne=https://a.example", "Żywe=https://b.example"))
        self.assertEqual([HISTORY], list(self.config.stay_services()))

    def test_a_blocked_key_is_not_replaced(self):
        commands.turn_on_stays(self.config, "Dawne=https://a.example", None)
        with mock.patch("radarek.sources.history_stays.HistoryStays.in_box", side_effect=SourceError(BLOCKED, "HTTP 403", 403)):
            self.assertIn("zablokował", commands.turn_on_stays(self.config, None, None))
        before = self.config.stay_services()
        self.assertIn("zablokował", commands.turn_on_stays(self.config, "Dawne=https://a.example/v2", None))
        self.assertEqual(before, self.config.stay_services())


if __name__ == "__main__":
    unittest.main()
