# :feature:ideas — AGENTS.md

Ideas for the app, written on the phone, stored on the user's server and answered from there.

## Scope & Files

| File | Purpose |
|---|---|
| `IdeasNavigation.kt` | Public contract: `IdeasRoute` + `NavGraphBuilder.ideasScreen()` |
| `IdeasScreen.kt` | `IdeasScreen` (stateful) → `IdeasContent` (stateless, screenshot-tested) |
| `IdeasViewModel.kt` | `IdeasUiState`, `IdeasViewModel` |
| `IdeasScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:ideas:testDebugUnitTest :feature:ideas:verifyPaparazziDebug
./gradlew :feature:ideas:recordPaparazziDebug   # only on intentional UI changes
```
