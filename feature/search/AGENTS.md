# :feature:search — AGENTS.md

Section "Loty": "Okazje" (cheap trips that the server found by itself), "Szukaj" (form, results by destination under a
map, price typed in from an airline's page) and "Obserwowane", which `:app` fills with `:feature:saved`.

## Scope & Files

| File | Purpose |
|---|---|
| `SearchNavigation.kt` | Public contract: `HomeRoute` + `NavGraphBuilder.homeScreen(HomeLinks, watched)` |
| `SearchScreen.kt` | `HomeScreen` (stateful) → `HomeContent` (stateless, screenshot-tested), tabs |
| `SearchViewModel.kt` | `SearchUiState`, `SearchViewModel` |
| `SearchForm.kt` | Both map cards, dates and filters in bottom sheets, saved searches |
| `SearchResults.kt` | Map with prices, one card for each destination |
| `DealsTab.kt`, `DealsViewModel.kt` | Deals, and why there are none ([ADR 0009](../../docs/decisions/0009-deals-and-route-history.md)) |
| `AirlineCheckSheet.kt` | "Sprawdź na stronie linii": opens airlines and saves a price by hand |
| `SearchScreenshotTest.kt`, `DealsScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:search:testDebugUnitTest :feature:search:verifyPaparazziDebug
./gradlew :feature:search:recordPaparazziDebug   # only on intentional UI changes
```
