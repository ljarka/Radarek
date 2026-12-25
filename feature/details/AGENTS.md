# :feature:details — AGENTS.md

One route over time, one flight (price rating, chart, statistics, note, target price), one watch rule (chart, cheapest flight) and the rule editor.

## Scope & Files

| File | Purpose |
|---|---|
| `DetailsNavigation.kt` | Public contract: `RoutePricesRoute`, `OfferDetailsRoute`, `RuleDetailsRoute`, `RuleEditorRoute` + `detailsScreens()` |
| `RouteScreen.kt`, `RouteViewModel.kt` | A whole route: lowest price day by day, cheapest dates |
| `OfferDetailsScreen.kt`, `OfferDetailsViewModel.kt` | One flight |
| `RuleDetailsScreen.kt`, `RuleEditorScreen.kt`, `RuleViewModels.kt` | One rule and its editor |
| `Common.kt` | Top bar, statistics grid, price dialog |
| `DetailsScreenshotTest.kt` | Paparazzi: every screen, light + dark |

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:details:testDebugUnitTest :feature:details:verifyPaparazziDebug
./gradlew :feature:details:recordPaparazziDebug   # only on intentional UI changes
```
