# 0006 — Honest flight sources

**Status:** accepted (owner's requirement)  
**Date:** 2026-12-25

## Context

Airlines have no public price API for private apps. Their websites use internal endpoints that change and refuse
robots. An app that guesses, or shows stale or invented prices, leads to a wrong purchase.

## Decision

- Every source shows its trust: `VERIFIED` (checked on a recorded real answer), `EXPERIMENTAL`, `DEEP_LINK_ONLY`.
- An endpoint is used only when it is publicly described. Where none is known the source only opens the airline's
  page, and the user can type the price in (`manual`).
- An unexpected answer or a currency without a rate is `PARSE_ERROR`. The app never fills gaps with a guess.
- Requests are few and slow. No disguise, no way around blocks, no hidden browser on the phone. A browser is used
  only on the server, only for Wizz Air, and only when the owner turns it on.
- Test data has its own source id and keys, replaces real sources while on, and is deleted when switched off.

## Consequences

- LOT and Google Flights give no automatic prices. Wizz Air gives them only through the server.
- Ryanair stays `EXPERIMENTAL` until someone follows [SOURCES.md](../SOURCES.md) with a real answer.
