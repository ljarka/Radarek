# :core:sources — AGENTS.md

Everything that talks to the outside: airline adapters, the user's server, exchange rates.
Read [docs/SOURCES.md](../../docs/SOURCES.md) before touching an airline.

| File | Purpose |
|---|---|
| `RyanairAdapter.kt`, `RyanairParser.kt` | The only automatic source on the phone, `EXPERIMENTAL` |
| `DeepLinkAdapter.kt`, `BookingLinks.kt` | Wizz Air, LOT, Google Flights: open the page, no prices |
| `FakeFlightSourceAdapter.kt` | Test data. Never searched together with real sources |
| `PoliteHttpClient.kt` | One request at a time, random pauses, 429 retried once, 403 never |
| `ExchangeRates.kt` | NBP table A, for prices in a foreign currency |
| `ServerHttp.kt` | One call to the user's server: key, errors in Polish, asking until it is ready |
| `RemoteScraperClient.kt`, `StayClient.kt` | Flights and stays of [server/API.md](../../server/API.md) |

## Rules

- An adapter never throws for a source problem: it returns a `SourceRun` with a status.
- An unknown answer is a `PARSE_ERROR`, never a guess. Nothing is `VERIFIED` without a recorded real answer.
- Tests use files from `src/test/resources`; no test touches the network. `server/` tests read the same files.

```bash
./gradlew :core:sources:testDebugUnitTest
```
