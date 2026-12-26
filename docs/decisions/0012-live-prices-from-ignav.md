# 0012 — Live prices from Ignav, with a hard limit

**Status:** proposed; in force once the owner types the key in (the owner tested Ignav on 2026-12-26)  
**Deciders:** owner, Claude  
**Date:** 2026-12-26  

## Context

Prices from Aviasales are usually a day or two old ([0011](0011-cached-prices-and-separate-tickets.md)), so a notification
could praise a price that is gone. The owner's test of [Ignav](https://ignav.com/docs) found Wizz Air, LOT, Ryanair and
about 15 other airlines from Poznań, Warsaw and Berlin, prices in PLN, at most 30 minutes old, and trips to Australia and
Brazil. The [terms](https://ignav.com/terms) let us keep the prices. 1000 requests are free, once; more cost 2 USD per 1000.
Ignav does not say where its data comes from.

## Decision

1. **Ignav confirms, it does not search.** After the other sources have answered, the server asks about the cheapest
   cached trip, at most 2 for one search and 2 for one look for deals. An answer is used again for 12 hours.
2. **A live price replaces the cached one** of the same airline and dates, also when it is higher; a deal that is no
   longer cheap disappears. When Ignav does not know the airline, nothing is proven: the cached price stays with its date.
3. **The phone waits for the answer.** A cached price is handed over only after the question about it.
4. **Far places:** when changes are allowed, at most 3 destinations are named and nobody else has reached one, a
   calendar (up to 6 requests, kept for a day) chooses 2 pairs of dates and a full question gives the trips.
5. **Hard limits in the database:** 900 requests ever and 20 a day (`RADAREK_IGNAV_LIMIT`, `RADAREK_IGNAV_DAILY`). A request
   is counted before it is sent. Over the limit everything works as without Ignav. `start.sh` prints the count.
6. **The key** is typed in with `start.sh --ignav` and stays in the server's volume.

## Alternatives considered

- Asking Ignav about every search: the free requests would be gone in a few days.
- Mixing its prices into the history of a route: a day with and a day without them could not be compared.
- Booking links from Ignav: another request each. The app opens Wizz Air or Google Flights with the dates filled in.

## Consequences

- With 20 requests a day the free allowance lasts at least 45 days. Then the owner decides whether to pay.
- Many rules share the daily limit, so late in the day some cached prices go out unconfirmed, with their date.
- Trips joined from separate tickets are not confirmed.
- `EXPERIMENTAL` until the owner compares a few prices with the airlines' pages.
