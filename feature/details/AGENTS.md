# :feature:details — AGENTS.md

TODO(agent): one sentence: what this vertical slice does for the user (link its task, T-xxx).

## Scope & Files

| File | Purpose |
|---|---|
| `DetailsNavigation.kt` | Public contract: `DetailsRoute` + `NavGraphBuilder.detailsScreen()` |
| `DetailsScreen.kt` | `DetailsScreen` (stateful) → `DetailsContent` (stateless, screenshot-tested) |
| `DetailsViewModel.kt` | `DetailsUiState`, `DetailsViewModel` |
| `DetailsScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:details:testDebugUnitTest :feature:details:verifyPaparazziDebug
./gradlew :feature:details:recordPaparazziDebug   # only on intentional UI changes
```
