# Roadmap & Status

Last updated: 2026-12-25

Statuses: `draft`, `ready`, `in-progress`, `done`, `blocked`. Task briefs live in [tasks/](tasks/README.md).

## Vision

One place that watches cheap flights from Poznań, Warsaw and Berlin, knows what a good price is and says so in time.

## Version 0.1

| Description | Status |
|---|---|
| Search, any destination, presets, groups, filters, sorting | `done` |
| Favourites, watch rules, price history, deal rating, alerts, baggage | `done` |
| Server with Docker, ideas from the app | `done` |
| Signed releases for Obtainium | `done` |

## Version 0.2: ideas from AZair

| Description | Status |
|---|---|
| Places by country, region, archipelago and continent | `done` |
| Hours of departure, another way back, club discounts, ticket-like cards | `done` |

## Version 0.3: maps

| Description | Status |
|---|---|
| Map in "from" and "to", full-screen choice by continent, region, country, airport | `done` |
| Connection drawn on every result and in the details | `done` |
| A price is rated for sure only after 7 days of readings | `done` |

## Version 0.4: Home, deals, price of a route

| Description | Status |
|---|---|
| New look: night blue and paper, serif headings, maps under content, floating bar | `done` |
| Home with "Wyszukiwarka" and "Okazje"; the server looks for deals by itself | `done` |
| Price history of a whole route | `done` |
| Areas over 30 airports take the largest ones, counter, clusters, typical weather ([ADR 0010](decisions/0010-airport-sizes-and-climate.md)) | `done`, to be seen on a phone |
| Borders of what a tap chooses on the full-screen map | `done`, to be seen on a phone |

## Next

| Description | Status |
|---|---|
| Compare a Ryanair price with the airline's page, record the answer and mark it `VERIFIED` ([SOURCES.md](SOURCES.md)); the phone already gets fares | `ready` |
| Prices of more airlines: the owner tests Travelpayouts with `server/tools/check_travelpayouts.py`; it becomes a source only if it has real prices of more airlines. Wizz Air refuses the server (HTTP 405), and we do not work around it | `in-progress` |
| Combine flights of different airlines, clearly as separate tickets | `blocked`: needs the line above |
| Look at the big map on a phone: it opens; borders, zoom, plane mode, dark theme still to check | `ready` |
| Smoke test on a device (`./scripts/maestro-smoke.sh`) | `ready` |
| Go through the ideas sent from the app | `ready` |

## Known debt

| Item | Where | Why it matters |
|---|---|---|
| Filter, back-off and Ryanair parser exist in Kotlin and Python | `core/`, `server/` | Change both; shared fixtures catch differences |
| Median mixes all departure dates of a route and trip length | `PriceRepository.routeHistory` | A holiday week may look expensive |
