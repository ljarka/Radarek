# :core:domain — AGENTS.md

Pure rules about prices. No Android UI, no database, no network, no clock: everything comes in as a parameter.

| File | Purpose |
|---|---|
| `PriceStats.kt` | `median`, `dropVsMedianPct`, 60-day statistics, all-time low |
| `DealRating.kt` | "Is this a good price?": level, reason and how certain it is |
| `AlertEvaluator.kt` | Does a price meet a watch rule (limit, then drop below the median once there are N samples) |
| `AlertDeduplicator.kt` | Cooldown, except for a further drop of 10% |
| `SourceHealth.kt` | HTTP code to status, when to warn, how long a refusing source rests |
| `Stays.kt` | Filtering and sorting of places to stay, when a watched price is news |
| `Offers.kt`, `BaggageFees.kt` | Filtering, sorting, flat baggage fee per airline (unknown fee is null, never 0) |

`SearchQuery.matches` and `SourceHealth.blockedUntil` have twins in `server/radarek/` (`model.py`,
`scanner.py`). Change both and both sets of tests.

```bash
./gradlew :core:domain:testDebugUnitTest
```
