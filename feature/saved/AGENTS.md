# :feature:saved — AGENTS.md

Favourite flights (the star) and watch rules, with "check now" and a one-tap rule for any destination.

## Scope & Files

| File | Purpose |
|---|---|
| `SavedNavigation.kt` | Public contract: `SavedRoute` + `NavGraphBuilder.savedScreen()` |
| `SavedScreen.kt` | `SavedScreen` (stateful) → `SavedContent` (stateless, screenshot-tested) |
| `SavedViewModel.kt` | `SavedUiState`, `SavedViewModel` |
| `SavedScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:saved:testDebugUnitTest :feature:saved:verifyPaparazziDebug
./gradlew :feature:saved:recordPaparazziDebug   # only on intentional UI changes
```
