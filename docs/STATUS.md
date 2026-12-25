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
| Connections of different airlines with a layover limit | `blocked`: needs one-way prices from a second airline |

## Version 0.3: maps

| Description | Status |
|---|---|
| Map in "from" and "to", full-screen choice by continent, region, country, airport | `done` |
| Connection drawn on every result and in the details | `done` |
| A price is rated for sure only after 7 days of readings | `done` |

## Next

| Description | Status |
|---|---|
| Compare a Ryanair price with the airline's page, record the answer and mark it `VERIFIED` ([SOURCES.md](SOURCES.md)); the phone already gets fares | `ready` |
| Check Wizz Air on the server against a real page | `ready` |
| Look at the big map on a phone: tap, zoom, plane mode, dark theme | `ready` |
| Smoke test on a device (`./scripts/maestro-smoke.sh`) | `ready` |
| Go through the ideas sent from the app | `ready` |

## Known debt

| Item | Where | Why it matters |
|---|---|---|
| Filter, back-off and Ryanair parser exist in Kotlin and Python | `core/`, `server/` | Change both; shared fixtures catch differences |
| Median mixes all departure dates of a route and trip length | `PriceRepository.routeHistory` | A holiday week may look expensive |
