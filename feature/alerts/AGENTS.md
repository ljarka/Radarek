# :feature:alerts — AGENTS.md

TODO(agent): one sentence: what this vertical slice does for the user (link its task, T-xxx).

## Scope & Files

| File | Purpose |
|---|---|
| `AlertsNavigation.kt` | Public contract: `AlertsRoute` + `NavGraphBuilder.alertsScreen()` |
| `AlertsScreen.kt` | `AlertsScreen` (stateful) → `AlertsContent` (stateless, screenshot-tested) |
| `AlertsViewModel.kt` | `AlertsUiState`, `AlertsViewModel` |
| `AlertsScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:alerts:testDebugUnitTest :feature:alerts:verifyPaparazziDebug
./gradlew :feature:alerts:recordPaparazziDebug   # only on intentional UI changes
```
