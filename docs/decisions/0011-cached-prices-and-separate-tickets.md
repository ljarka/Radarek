# 0011 — Prices from Travelpayouts and trips on separate tickets

**Status:** accepted (owner, 2026-12-25)  
**Deciders:** owner, Claude  
**Date:** 2026-12-25  

## Context

Only Ryanair could be read live. Wizz Air refuses the server (HTTP 405), and we do not work around refusals. The owner
wants more airlines and trips that join flights of different airlines. A test with the owner's free Travelpayouts token
found Wizz Air, LOT, easyJet, Eurowings and many more from Poznań, Warsaw and Berlin. The prices come from searches of
other Aviasales users: usually about 30 hours old, at most a week. One-way prices are few.

## Decision

1. **Travelpayouts Data API is a source of the server only**, `EXPERIMENTAL`, off until the owner types the token in with
   `start.sh --travelpayouts`. The token stays in the server's volume, never in the repository, a log or an address.
2. **A cached price never pretends to be live.** Offers carry `foundOn`, the day of the search, read from the link of the
   answer. The app shows it at every price and asks to check the price with the airline, also in alerts.
3. **Ryanair is left to its live source**, so that an old fare does not hide a fresh one.
4. **Deals compare a source with itself.** A new airline that is always cheaper is not a deal.
5. **Joined trips are optional** (`separateTickets`) and list every ticket with its price and page. Two kinds: other
   airlines there and back, and, when changes are allowed, a change at one airport that takes 3 to 12 hours. Only trips
   cheaper than one ticket on the same dates are shown. They stay out of the price statistics of a route.
6. **Limits for one search:** 4 routes, 2 airports of change per route, 4 months, 36 requests to Ryanair. A refusal stops
   the source and makes it rest.

## Alternatives considered

- Kiwi, Amadeus and similar APIs: closed to new private users, or paid.
- Joining flights on the phone: many requests on battery.
- Changes shorter than 3 hours: separate tickets mean that nobody waits for a late passenger.

## Consequences

- The day in `foundOn` is our reading of `search_date` in the link; the documentation shows it but does not explain it.
- Few one-way prices mean few joined trips with Wizz Air. Ryanair with Ryanair through a third airport works without them.
- `cheapestPerDay` of Ryanair is known from public code and not confirmed on a live answer from here.
