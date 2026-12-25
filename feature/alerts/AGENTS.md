# :feature:alerts — AGENTS.md

The list of everything the app has notified about: deals and broken sources, newest first, with buying and muting.

## Scope & Files

| File | Purpose |
|---|---|
| `AlertsNavigation.kt` | Public contract: `AlertsRoute` + `NavGraphBuilder.alertsScreen()` |
| `AlertsScreen.kt` | `AlertsScreen` (stateful) → `AlertsContent` (stateless, screenshot-tested) |
| `AlertsViewModel.kt` | `AlertsUiState`, `AlertsViewModel` |
| `AlertsScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:alerts:testDebugUnitTest :feature:alerts:verifyPaparazziDebug
./gradlew :feature:alerts:recordPaparazziDebug   # only on intentional UI changes
```
