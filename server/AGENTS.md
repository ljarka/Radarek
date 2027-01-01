# server — AGENTS.md

Python server that runs around the clock in Docker: repeats the app's searches and stores the ideas. The API is in
[API.md](API.md), installation in [README.md](README.md).

| File | Purpose |
|---|---|
| `radarek/__main__.py` | Commands: `serve`, `token`, `travelpayouts`, `ignav`, `stays`, `ideas`, `idea` |
| `radarek/api.py` | HTTP API (Flask on Waitress); every address needs the key |
| `radarek/scanner.py` | One search at a time, joined by all who ask for the same (`ask`), the loop, rest after a refusal |
| `radarek/far.py` | Airports too far for Ryanair, made from the app's list |
| `radarek/deals.py` | What counts as a deal; the one question asked about every route |
| `radarek/combine.py` | Joins one-way flights on separate tickets ([ADR 0011](../docs/decisions/0011-cached-prices-and-separate-tickets.md)) |
| `radarek/stays.py` | Places to stay: areas, search, comparison, the block of a key ([ADR 0014](../docs/decisions/0014-stays.md)) |
| `radarek/stay_scan.py` | The daily look at regions, usual prices, deals, watched places |
| `radarek/stay_match.py` | Whether places of two sources are the same one; in doubt they are not |
| `radarek/store.py` | SQLite in `/data`: searches, prices, runs, route days, ideas |
| `radarek/model.py` | The app's JSON shapes, strict validation, `matches` |
| `radarek/rates.py` | NBP exchange rates |
| `radarek/sources/` | Ryanair (HTTP), Aviasales (Travelpayouts API, cached prices), Wizz Air (optional browser), Ignav (confirms prices live, [ADR 0012](../docs/decisions/0012-live-prices-from-ignav.md)), `history_stays.py` and `live_stays.py` (stays) |
| `tools/check_travelpayouts.py` | What Travelpayouts knows, run by hand with the owner's token; not in the image |
| `tools/check_ignav.py` | The same for Ignav; not in the image |

## Rules

- JSON names and meaning are shared with the app. Tests read the app's fixtures in
  `core/sources/src/test/resources`, so a change on one side fails on the other.
- No hiding that requests are automated and no way around blocks. Refused means: rest and tell the user.
- Services with prices of stays have no address and no name in this repository: the owner sets them on the server.
  Nothing from `live_stays.py` may reach the database.
- `docker-compose.yml` must stay isolated: it may run next to other people's containers.
- Every request to Ignav may cost money: it goes through `Store.spend`, without exceptions.
- Every question about stays goes through `Stays._ask`. A blocked key is never replaced with a new one.
- `radarek/stay_areas.json` is the same file as in `core/ui/src/main/res/raw`; a test compares them.
- Dependencies are pinned. Ask before adding one.

## Ideas from the app

```bash
docker compose exec radarek python -m radarek ideas                         # the list
docker compose exec radarek python -m radarek idea 3f2a planned "W 0.2"     # answer shown in the app
```

## Verification

```bash
pip install -r requirements.txt && python -m unittest discover -s tests -t .
```
