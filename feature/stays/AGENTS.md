# :feature:stays — AGENTS.md

Section "Noclegi": places to stay in Poland, never joined with flights. Deals by region, search, one place with the history
of its price, watching and its own alerts ([ADR 0014](../../docs/decisions/0014-stays.md)). Prices come only from the server.

## Scope & Files

| File | Purpose |
|---|---|
| `StaysNavigation.kt` | Public contract: `StaysRoute`, `NavGraphBuilder.staysScreens()`, `NavController.openStay()` |
| `StaysScreen.kt`, `StaysViewModel.kt` | The three tabs, `StaysUiState` |
| `DealsTab.kt`, `SearchTab.kt`, `WatchedTab.kt` | Okazje with the map of regions, the form, what is watched |
| `StayQuery.kt`, `StaySheets.kt`, `AreaPicker.kt` | What is looked for, its sheets and the choice of places |
| `StayAreaScreen.kt` | One region: cheap weekends and dates |
| `StayResultsScreen.kt`, `StayResultsViewModel.kt` | One search; filters and sorting work on the phone |
| `StayPlaceScreen.kt`, `StayPlaceViewModel.kt` | One place: price now, history, similar places, Google Maps |
| `StayAlertsScreen.kt` | Under the bell |
| `StayWatching.kt` | Starts and ends watching |
| `Parts.kt`, `Charts.kt`, `Photos.kt`, `StayTexts.kt` | Cards, charts, photos, words |
| `StaysScreenshotTest.kt`, `Samples.kt` | Paparazzi: every distinct state, light + dark, on invented data |

## Rules

- A blocked or silent source is said with `SourceNotice`; "nothing free" only after a real answer.
- "Taniej niż zwykle" needs 14 days of history; before that only the comparison with similar places.
- Ratings go from 0 to 5.
- `:core:data`, `:core:model`, `:core:ui` only. **NEVER** depends on another feature.

## Verification

```bash
./gradlew :feature:stays:testDebugUnitTest :feature:stays:verifyPaparazziDebug
./gradlew :feature:stays:recordPaparazziDebug   # only on intentional UI changes
```
