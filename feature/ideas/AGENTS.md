# :feature:ideas — AGENTS.md

TODO(agent): one sentence: what this vertical slice does for the user (link its task, T-xxx).

## Scope & Files

| File | Purpose |
|---|---|
| `IdeasNavigation.kt` | Public contract: `IdeasRoute` + `NavGraphBuilder.ideasScreen()` |
| `IdeasScreen.kt` | `IdeasScreen` (stateful) → `IdeasContent` (stateless, screenshot-tested) |
| `IdeasViewModel.kt` | `IdeasUiState`, `IdeasViewModel` |
| `IdeasScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:ideas:testDebugUnitTest :feature:ideas:verifyPaparazziDebug
./gradlew :feature:ideas:recordPaparazziDebug   # only on intentional UI changes
```
