# :feature:settings — AGENTS.md

Settings: notifications, background checks, sources, the user's server, baggage, backup, updates.

## Scope & Files

| File | Purpose |
|---|---|
| `SettingsNavigation.kt` | Public contract: `SettingsRoute` + `NavGraphBuilder.settingsScreen()` |
| `SettingsScreen.kt` | `SettingsScreen` (stateful) → `SettingsContent` (stateless, screenshot-tested) |
| `SettingsViewModel.kt` | `SettingsUiState`, `SettingsViewModel` |
| `SettingsSections.kt` | One composable per card |
| `ServerSection.kt` | The server and its sources in plain words; `sendsKeyInTheOpen` warns about plain http |
| `SettingsScreenshotTest.kt` | Paparazzi: every distinct state, light + dark |

Options without effect while the server is on (`AppSettings.serverOn`) are hidden: the phone's sources and test data.

## Dependencies & Boundaries

- `:core:data`, `:core:model`, `:core:ui` (+ `:core:testing` in tests) via `convention.android.feature`.
- **NEVER** depends on another feature. Needs data from one? Contract in `:core:model`.

## Verification

```bash
./gradlew :feature:settings:testDebugUnitTest :feature:settings:verifyPaparazziDebug
./gradlew :feature:settings:recordPaparazziDebug   # only on intentional UI changes
```
