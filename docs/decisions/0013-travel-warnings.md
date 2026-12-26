# 0013 — Travel warnings written into the app

**Status:** accepted (owner, 2026-12-26)  
**Deciders:** owner, Claude  
**Date:** 2026-12-26  

## Context

Dangerous countries were left out of the list of places. The owner wants to choose from all of them, with a warning shown
like the typical weather.

## Decision

1. `TravelWarnings` lists countries with level 4 ("Nie jedź") of the Polish foreign ministry (MSZ) for the whole territory.
   Warnings for a part of a country and lower levels are not shown.
2. The warning always carries the day the list was checked, because the ministry changes levels several times a year.
3. A country with closed skies says "brak lotów": now only Ukraine.
4. Airports of these countries go last in `AirportSizes`, so a chosen continent does not spend its 30 places on them.

## Source

The official page is odyseusz.gov.pl/kraje, which was not readable from the build environment. The list of 2026-12-25 comes
from safeintravel.pl/ostrzezenia-msz, which repeats it by alphabet. It was cut after Somalia, so Sudan and South Sudan
come from its country pages, and Syria and Ukraine from press lists of June 2026. Venezuela has had level 3
since June 2026. No other country from the end of the alphabet was checked one by one.

To update: read the official page, change `dangerous` and `checkedOn`, record the screenshots, run
`scripts/world-map/airport-sizes.py`.

## Alternatives considered

- Reading the warnings live: a new service for the phone or server to ask, to be agreed with the owner first.

## Consequences

- No warning means only that the country was not on the list that day.
