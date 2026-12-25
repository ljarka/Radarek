# :feature:search — AGENTS.md

Finds flights: form with presets and airport groups, results with ratings, price typed in from an airline's page.

## Scope & Files

| File | Purpose |
|---|---|
| `SearchNavigation.kt` | Public contract: `SearchRoute` + `NavGraphBuilder.searchScreen()` |
| `SearchScreen.kt` | `SearchScreen` (stateful) → `SearchContent` (stateless, screenshot-tested) |
| `SearchViewModel.kt` | `SearchUiState`, `SearchViewModel` |
| `SearchForm.kt` | Route, dates and filters |
| `AirlineCheckSheet.kt` | "Sprawdź na stronie linii": opens airlines and saves a price by hand |
| `SearchScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:search:testDebugUnitTest :feature:search:verifyPaparazziDebug
./gradlew :feature:search:recordPaparazziDebug   # only on intentional UI changes
```
