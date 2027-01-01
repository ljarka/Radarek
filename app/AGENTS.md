# :app — AGENTS.md

Thin shell: Application, the single Activity and root navigation.

| File | Purpose |
|---|---|
| `MainApplication.kt` | Hilt, WorkManager with Hilt's factory, notification channels, schedules background checks |
| `MainActivity.kt` | Edge-to-edge, `AppTheme`, opens what a tapped notification asks for |
| `AppNavigation.kt` | Bottom bar (Loty, Noclegi, Ustawienia) and NavHost: adds each feature's screens, wires callbacks between features |
| `AppSmokeTest.kt` | The real app walked through on test data, without a device |

## Rules

- The only module that depends on `:feature:*` modules.
- **NEVER** put feature UI, feature state or data access here.
- `AppNavigation.kt` and the manifest are critical paths (`scripts/critical-paths.txt`).

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
./scripts/maestro-smoke.sh   # device/emulator: maestro/smoke.yaml
```
