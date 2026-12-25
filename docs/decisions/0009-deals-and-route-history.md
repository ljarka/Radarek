# 0009 — Deals and price history of a route

**Status:** accepted (owner, 2026-12-25)  
**Deciders:** owner, Claude  
**Date:** 2026-12-25  

## Context

The owner wants to see exceptionally cheap flights without searching, and how the price of a route changed over time.
A price is a deal only compared with earlier prices, and collecting them takes time.

## Decision

1. **The server looks for deals by itself**: any destination from the home airports, one airport at a time, a stay of
   2 to 7 days in the next 3 months. The phone only reads the answer, so it costs no battery.
2. **A deal** is at least 30% below the usual price of the route, or the lowest so far and at least 10% below the usual
   one. Both need 7 different days of readings. The usual price is the median of the lowest prices of each day.
3. **Before that** the cheapest destinations are shown as "cheap compared with other destinations", never as deals.
4. **The history of a route** is the lowest price of each day, from the server and this phone together. The chart says since when
   prices are collected and leaves the days before empty.
5. **Look**: sibling of the owner's Picfort and Toad. Own colors are the default, colors of the phone are an option.
   "Glass" is a translucent surface, not a blur library.

## Alternatives considered

- Looking for deals on the phone: many requests on battery, and Android delays them.
- A fixed price limit: 200 zł is cheap for one destination and usual for another.
- Buying historical prices: another service and cost, for something that comes in a week by itself.

## Consequences

- Deals need the server in version 0.4 or newer; the app says so when it is older or missing.
- The history compares different departure dates, so holidays may look expensive.
