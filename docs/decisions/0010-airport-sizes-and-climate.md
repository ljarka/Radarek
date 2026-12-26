# 0010 — Airport sizes and typical weather

**Status:** accepted (owner, 2026-12-25)  
**Deciders:** owner, Claude  
**Date:** 2026-12-25  

## Context

A search takes up to 30 departure airports, and choosing a continent was refused. The owner wants the 30 largest
airports of everything chosen instead, a counter on the map, airports grouped from far away, and a hint what weather
to expect on the dates of the trip.

## Decision

1. **An area never blocks a choice** (`PlacesChoice`): airports tapped one by one always stay, and the chosen areas share
   the rest of the limit, the largest airports first. The limit is only for "from"; destinations have none.
2. **Largest means passengers a year** from Wikidata (P3872, CC0), written into the app by
   `scripts/world-map/airport-sizes.py`. The phone asks nobody. Numbers are from different years.
3. **Weather is a monthly average**, never a forecast: NASA POWER 2001-2020 (public data), written by
   `scripts/world-map/climate.py`. The app shows only the numbers, without "zwykle" (owner, 2026-12-26); when places or months differ too much, it shows the coldest and
   the warmest by name, because nothing at all looked like a fault (owner, 2026-12-25).
4. **Clusters** are counted on the phone (`MapCluster`), so screenshots and tests see the same as MapLibre draws.

## Alternatives considered

- Number of connections from OpenFlights: from 2014, without Berlin Brandenburg.
- A weather service: a new third party that sees the plans, for something known in advance.

## Consequences

- A new airport needs three scripts: `build.js`, `airport-sizes.py`, `climate.py`; tests fail when one was left out.
- One climate cell is about 50 km: small islands and mountains look milder than they are.
- Choosing 30 airports takes longer to search than a few.
