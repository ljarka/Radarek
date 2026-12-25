"""Foreign prices in PLN, by the average rates of the National Bank of Poland. The twin of the app's ExchangeRates."""

import json
import time
import urllib.request

URL = "https://api.nbp.pl/api/exchangerates/tables/A/?format=json"
KEEP_SECONDS = 12 * 3600


def download() -> str:
    request = urllib.request.Request(URL, headers={"Accept": "application/json", "User-Agent": "Radarek"})
    with urllib.request.urlopen(request, timeout=20) as response:
        return response.read(1_000_000).decode("utf-8")


class Rates:
    def __init__(self, load=download):
        self.load = load
        self.known: dict[str, float] = {}
        self.asked_at: float | None = None

    def _rate(self, currency: str) -> float | None:
        if self.asked_at is None or time.monotonic() - self.asked_at > KEEP_SECONDS:
            try:
                self.known = {rate["code"]: float(rate["mid"]) for rate in json.loads(self.load())[0]["rates"]}
                self.asked_at = time.monotonic()
            except (OSError, ValueError, KeyError, IndexError, TypeError):
                pass  # The rates known so far are better than no price.
        return self.known.get(currency)

    def to_pln(self, offer: dict) -> dict | None:
        """The offer in PLN with the airline's own price kept, or None when there is no rate."""
        if offer["currency"] == "PLN":
            return offer
        rate = self._rate(offer["currency"])
        if rate is None:
            return None
        return {
            **offer,
            "price": round(offer["price"] * rate, 2),
            "currency": "PLN",
            "originalPrice": offer["price"],
            "originalCurrency": offer["currency"],
        }
