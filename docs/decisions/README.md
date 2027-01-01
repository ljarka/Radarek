# Architecture decision records (ADRs)

Each file documents one significant decision: context, decision, consequences. Agents read the
ADRs a module's `AGENTS.md` links before changing that module. Create one with
`./scripts/new-adr.sh "<title>"` ([TEMPLATE.md](TEMPLATE.md)); it appends a row below.

An accepted ADR is changed only by the owner's decision: add an "Amendment YYYY-MM-DD" section
or a new ADR that supersedes it, never a silent edit.

## Index

| ADR | Topic |
|---|---|
| [0001](0001-modular-architecture.md) | Multi-module architecture for small agent contexts |
| [0002](0002-ktlint.md) | ktlint for Kotlin code style, pre-commit hook and CI |
| [0003](0003-deterministic-screenshot-tests.md) | Paparazzi screenshot tests under a fixed runtime |
| [0004](0004-agent-guardrails.md) | Guardrails for agent changes: scope, secrets, debt radar, KPIs |
| [0005](0005-serial-ksp.md) | One KSP task at a time (parallel KSP2 lost Hilt code) |
| [0006](0006-honest-flight-sources.md) | No invented endpoints or prices; trust shown per source |
| [0007](0007-own-server.md) | The user's own server and what stays on the phone |
| [0008](0008-maps.md) | Maps |
| [0009](0009-deals-and-route-history.md) | Deals and price history of a route |
| [0010](0010-airport-sizes-and-climate.md) | Airport sizes, the limit of airports and typical weather |
| [0011](0011-cached-prices-and-separate-tickets.md) | Prices from Travelpayouts and trips on separate tickets |
| [0012](0012-live-prices-from-ignav.md) | Live prices from Ignav, with a hard limit |
| [0013](0013-travel-warnings.md) | Travel warnings written into the app |
| [0014](0014-stays.md) | Places to stay as a separate part of the app |
