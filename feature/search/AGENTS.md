# :feature:search — AGENTS.md

TODO(agent): one sentence: what this vertical slice does for the user (link its task, T-xxx).

## Scope & Files

| File | Purpose |
|---|---|
| `SearchNavigation.kt` | Public contract: `SearchRoute` + `NavGraphBuilder.searchScreen()` |
| `SearchScreen.kt` | `SearchScreen` (stateful) → `SearchContent` (stateless, screenshot-tested) |
| `SearchViewModel.kt` | `SearchUiState`, `SearchViewModel` |
| `SearchScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

## Dependencies & Boundaries

- `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:search:testDebugUnitTest :feature:search:verifyPaparazziDebug
./gradlew :feature:search:recordPaparazziDebug   # only on intentional UI changes
```
