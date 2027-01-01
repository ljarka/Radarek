# Flight sources

| Source | Trust | On the phone | On the server |
|---|---|---|---|
| Ryanair | `EXPERIMENTAL` | Fare finder `farfnd/v4/roundTripFares`, `oneWayFares` for another way back | The same, and `cheapestPerDay` for joining flights |
| Wizz Air | `EXPERIMENTAL` | Link only (`DEEP_LINK_ONLY`) | Browser, off by default, exact dates only |
| LOT | `DEEP_LINK_ONLY` | Link to the start page | None |
| Aviasales (Travelpayouts Data API) | `EXPERIMENTAL` | None | Cached prices of many airlines, needs the owner's token ([ADR 0011](decisions/0011-cached-prices-and-separate-tickets.md)) |
| Ignav | `EXPERIMENTAL` | None | Checks the best cached prices live and fills in far places; needs the owner's key, limited requests ([ADR 0012](decisions/0012-live-prices-from-ignav.md)) |
| Stays, history | `EXPERIMENTAL` | None | Set by the owner with `start.sh --stays`, never named here ([ADR 0014](decisions/0014-stays.md)). Asked live on 2027-01-01, a recorded answer without addresses is in `server/tests/data` |
| Stays, live search | `EXPERIMENTAL` | None | The same command, needs a key. Written from the documentation, **not checked live**: the tests use invented answers |
| Google Flights | `DEEP_LINK_ONLY` | Link with route and dates | None |
| Dane testowe | `TEST_DATA` | Made-up prices | None |

`server/tools/check_travelpayouts.py` shows what Travelpayouts knows; the owner ran it on 2026-12-25 and got prices of about
50 airlines. Fixtures in `aviasales/` follow the fields it printed, with invented flights and prices.

Trips with a change on one ticket come from Aviasales when `directOnly` is off. One answer holds the 1000 cheapest trips, so
destinations missing from it are asked for by name, at most 120 questions a search. Far places depend on what other people
have searched for, so an empty answer does not mean that there are no flights.

`server/tools/check_ignav.py` does the same for Ignav; the owner ran it on 2026-12-26 and got all three airlines the app cares
about and 415 prices in PLN, the oldest 3 minutes old. Ignav does not say where its data comes from. Tests build its answers
from the fields in the [documentation](https://ignav.com/docs/response-format), with invented flights and prices.

Nothing is `VERIFIED` yet: the app was built in an environment without access to airline sites. The Ryanair
fixtures in `core/sources/src/test/resources/ryanair` were written by hand from public descriptions.

## Checking Ryanair on a real answer

1. Take a request from `RyanairAdapter.requestUrls` (or `request_urls` in `server/radarek/sources/ryanair.py`) and open
   it in a browser or with `curl` from a home connection:
   ```bash
   curl -s 'https://www.ryanair.com/api/farfnd/v4/roundTripFares?departureAirportIataCode=POZ&outboundDepartureDateFrom=2027-02-01&outboundDepartureDateTo=2027-02-28&inboundDepartureDateFrom=2027-02-03&inboundDepartureDateTo=2027-03-05&durationFrom=2&durationTo=5&adultPaxCount=1&market=pl-pl&currency=PLN&searchMode=ALL' | head -c 1500
   ```
2. Save the answer as `core/sources/src/test/resources/ryanair/recorded_<date>.json` and add a test that reads it, in
   `RyanairAdapterTest` and `server/tests/test_sources.py`.
3. Compare two or three prices with the airline's page: base price per person, both ways, right currency.
4. Do the same with `RyanairAdapter.wayBackUrl` (`oneWayFares`); its fixture is hand-written too.
5. If all of it fits, set `SourceTrust.VERIFIED` in the adapter and `trust = "VERIFIED"` on the server.

If the answer is a 403 or a changed shape, the app says so by itself: Ustawienia shows the last status, and after
three runs without a price there is a warning in Alerty.

## Adding an airline safely

1. Find how the airline's own page gets prices: browser tools, Network tab, one manual search. Check the site's terms.
   No request may need a login, a captcha or a copied session.
2. Save one real answer as a fixture. **Without a real answer, add only a link**: an entry in `DeepLinkAdapter` and
   `BookingLinks`, then stop here.
3. Write a parser with only the needed fields, none of them optional without a reason, so that a changed answer becomes
   a `PARSE_ERROR` instead of a wrong price. Test it on the fixture, an empty answer and a changed shape.
4. Write the adapter (`FlightSourceAdapter`), sending requests only through `PoliteHttpClient`. It returns a `SourceRun`
   for every failure. Convert foreign prices with `ExchangeRates.toPln`.
5. Add it to `DataModule.adapters`, its name to `Places` and its baggage fee to `AppSettings.baggageRoundTripPln`.
6. Mark it `EXPERIMENTAL`. After the prices were compared with the page for a few days, make it `VERIFIED`.
7. If it needs a browser it belongs only on the server: a class in `server/radarek/sources/`, off by default.
