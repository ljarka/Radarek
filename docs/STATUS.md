# Roadmap & Status

Last updated: 2026-12-26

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

## Version 0.5: more airlines

| Description | Status |
|---|---|
| Prices of many airlines from Travelpayouts on the server, with their age ([ADR 0011](decisions/0011-cached-prices-and-separate-tickets.md)) | `done`, waits for the token on the owner's server |
| Trips joined from separate tickets: other airlines there and back, or a change | `done`, not yet seen with real prices |

## Version 0.5.1

| Description | Status |
|---|---|
| Typical weather of places far apart: the coldest and the warmest | `done` |
| The whole world to choose from: 634 airports on six continents; far places are searched with changes | `done`, amount of far prices on Aviasales not yet seen |
| Notification about an exceptional deal without a rule, at most one a day | `done`, needs 7 days of prices on the server |

## Version 0.6: live prices

| Description | Status |
|---|---|
| Ignav checks the best cached prices before a notification and finds far trips, with a hard limit ([ADR 0012](decisions/0012-live-prices-from-ignav.md)) | `done`, waits for the key on the owner's server |

## Version 0.5.2

| Description | Status |
|---|---|
| Dangerous countries can be chosen, with a warning next to the weather ([ADR 0013](decisions/0013-travel-warnings.md)) | `done` |

## Version 0.5.3

| Description | Status |
|---|---|
| The limit of a rule is suggested from real prices of its places and dates, with the reason | `done` |
| Wide searches of far places: no pointless questions, and the phone asks again until the server is ready instead of one long wait | `done`, not yet seen on the owner's server |
| With the server on, options without effect are hidden and its sources are described in plain Polish | `done` |

## Version 0.5.4

| Description | Status |
|---|---|
| One tap clears the filters, in the filters and on empty results | `done` |
| Sliders do not fight with scrolling of the sheet or the rule editor | `done`, to be felt on a phone |
| A server out of reach is said plainly in Polish, with a way to try again | `done` |

## Version 0.5.5

| Description | Status |
|---|---|
| A broken connection never looks like no flights: a card shows where the way to the prices breaks, earlier prices stay with their time, and everything asks again by itself when the connection is back | `done`, to be tried on a phone in plane mode |

## Version 0.6.0: stays (released from `claude/project-thread-wwusps`, joins main once the owner has tried it)

| Description | Status |
|---|---|
| Server: search, daily look at 12 regions, history, deals, watches ([ADR 0014](decisions/0014-stays.md)) | `done`, tried live in the cloud, off until `start.sh --stays` |
| Server: live prices for searches, the same place found in the source with the history | `done`, tests on invented answers; the first real search with the owner's key is still to be seen |
| App: section Noclegi, bottom bar Loty / Noclegi / Ustawienia, new icon | `done`, to be tried on a phone, the map of results above all |

## Version 0.6.1 (same branch)

| Description | Status |
|---|---|
| Deals of regions on a full-screen map: two fingers or a double tap bring it closer, prices do not cover small regions | `done`, tested with simulated fingers, to be felt on a phone |
| Searching in all of Poland: 8 big regions beside the 12 known ones, several at once; needs the server of this version | `done` |

## Next

| Description | Status |
|---|---|
| Compare a Ryanair price with the airline's page, record the answer and mark it `VERIFIED` ([SOURCES.md](SOURCES.md)); the phone already gets fares | `ready` |
| Compare POZ-STN and POZ-LTN on 2027-01-25 (66 and 96 PLN from Ignav) with the airlines | `ready` |
| Compare a few prices from Aviasales with the airlines, and see how many joined trips real data gives | `ready` |
| Look at the big map on a phone: it opens; borders, zoom, plane mode, dark theme still to check | `ready` |
| Smoke test on a device (`./scripts/maestro-smoke.sh`) | `ready` |
| Go through the ideas sent from the app | `ready` |

## Known debt

| Item | Where | Why it matters |
|---|---|---|
| Regions of Poland are in two identical files | `server/radarek/stay_areas.json`, `core/ui/src/main/res/raw/` | A server test compares them |
| Filter, back-off and Ryanair parser exist in Kotlin and Python | `core/`, `server/` | Change both; shared fixtures catch differences |
| `foundOn` rests on `search_date` in the link of a Travelpayouts answer | `server/radarek/sources/travelpayouts.py` | If the meaning differs, the shown age is wrong |
| Median mixes all departure dates of a route and trip length | `PriceRepository.routeHistory` | A holiday week may look expensive |
