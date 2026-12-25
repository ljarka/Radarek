# :core:model — AGENTS.md

Models and contracts shared by every module. The JSON of the `@Serializable` ones is also what the server speaks.

| File | Purpose |
|---|---|
| `SearchQuery.kt` | What to look for: airports, dates, stay, filters. No destinations means anywhere |
| `FlightOffer.kt` | One price from one source; `offerKey` is the same flight on the same dates |
| `WatchRule.kt`, `SavedOffer.kt`, `Alert.kt`, `Idea.kt` | What the user keeps |
| `FlightSource.kt` | `FlightSourceAdapter` contract, `SourceTrust`, `SourceRun` |
| `FlightSearchRepository.kt` | Search on the phone or through the server; implemented in `:core:data` |
| `World.kt`, `Regions.kt` | Airports by country; groups to choose from (country, region, archipelago, continent) |
| `Nearby.kt` | Neighbouring airports; twin of `server/radarek/nearby.py` |
| `HourRange.kt` | Hours of departure |
| `Places.kt` | Polish names of airports, airlines and sources |

## Rules

- No Compose, no Android UI, no network, no database. Models are immutable, with small pure helpers only.
- A changed or new JSON field: give it a default, update the fixtures in `core/sources/src/test/resources/server`
  and `server/radarek/model.py`.

```bash
./gradlew :core:model:testDebugUnitTest
```
