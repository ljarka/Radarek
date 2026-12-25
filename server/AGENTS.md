# server — AGENTS.md

Python server that runs around the clock in Docker: repeats the app's searches and stores the ideas. The API is in
[API.md](API.md), installation in [README.md](README.md).

| File | Purpose |
|---|---|
| `radarek/__main__.py` | Commands: `serve`, `token`, `ideas`, `idea` |
| `radarek/api.py` | HTTP API (Flask on Waitress); every address needs the key |
| `radarek/scanner.py` | One search at a time, the loop, rest after a refusal |
| `radarek/deals.py` | What counts as a deal; the one question asked about every route |
| `radarek/store.py` | SQLite in `/data`: searches, prices, runs, route days, ideas |
| `radarek/model.py` | The app's JSON shapes, strict validation, `matches` |
| `radarek/rates.py` | NBP exchange rates |
| `radarek/sources/` | Ryanair (HTTP), Wizz Air (optional browser) |
| `tools/check_travelpayouts.py` | Test of a possible source, run by hand with the owner's token; not in the image |

## Rules

- JSON names and meaning are shared with the app. Tests read the app's fixtures in
  `core/sources/src/test/resources`, so a change on one side fails on the other.
- No hiding that requests are automated and no way around blocks. Refused means: rest and tell the user.
- `docker-compose.yml` must stay isolated: it may run next to other people's containers.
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
