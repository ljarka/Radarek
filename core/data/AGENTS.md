# :core:data — AGENTS.md

Repositories, background checks and notifications. Features depend on this module for all their data.

| File | Purpose |
|---|---|
| `AppSettings.kt` | All settings as one JSON value in DataStore; a new field needs only a default |
| `PriceRepository.kt` | Records prices; history, medians and `DealRating` |
| `Repositories.kt` | Favourites, watch rules, alerts, source runs, `TestDataCleaner` |
| `SearchRepositories.kt` | Search on the phone or through the server, chosen by the settings |
| `ConnectionDoctor.kt`, `Connectivity.kt` | Tells a broken connection from no flights, says where it breaks, waits until it is back |
| `DealsMemory.kt` | The last deals, for when the server is out of reach |
| `StayRepository.kt` | Questions about stays; `StayReply` says why there is no answer |
| `StayWatches.kt`, `StayNotifications.kt` | Watched stays and their alerts, in DataStore; `StayChecker` runs with every check |
| `StayPhotos.kt` | Photos of places, in memory only |
| `ScanEngine.kt` | One check of everything watched, on the phone or by downloading from the server |
| `ScanWorker.kt` | WorkManager: periodic check and "check now" |
| `AlertEngine.kt`, `AlertNotifications.kt` | Evaluate, drop repeats, log, notify; channels `deals` and `health` |
| `IdeaRepository.kt` | Ideas written on the phone, exchanged with the server |
| `WatchBackup.kt` | Watch rules as a JSON file |

## Rules

- The current time comes from the injected `Clock`.
- `EMPTY` is an answer. A failure is diagnosed by `ConnectionDoctor` and never shown as no flights; a rule not checked keeps its old time.
- Test data replaces real sources, it is never added to them.
- An alert without a rule (`EXCEPTIONAL`) is only for a price 30% below the usual one, never for a route known briefly.
- `DataLayerTest` runs the whole layer on an in-memory database; add a case there for a new flow.

```bash
./gradlew :core:data:testDebugUnitTest
```
