# :core:database — AGENTS.md

Room database `radarek.db`: `price_history`, `saved_offers`, `watch_rules`, `alert_log`, `source_runs`, `ideas`.

- Only `:core:data` uses this module; features see models from `:core:model`, never entities.
- Schemas are exported to `schemas/`. After the first release every change needs a new version **and a
  migration**: the price history is what the ratings and alerts rest on, so never use a destructive fallback.
  `MigrationTest` in `:core:data` updates a database made from `1.json`, the schema of release 0.1.0.
- `price_history` rows are added, never updated. Test data has the source `fake` and is left out of all statistics.

```bash
./gradlew :core:database:compileDebugKotlin
```
