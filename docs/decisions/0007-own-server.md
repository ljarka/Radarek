# 0007 — The user's own server

**Status:** accepted (owner's requirement)  
**Date:** 2026-12-25

## Context

Android delays background work, and frequent checks cost battery. The owner wants checks around the clock, and a
place where ideas written in the app are kept. The server will run on the owner's computer, and first on a VPS that
also hosts another service.

## Decision

- A small Python server (Flask, Waitress, SQLite) in one container. The app works fully without it.
- The app sends its searches and downloads what was found after a cursor. Rules, favourites and alerts stay on the
  phone, so there is one implementation of the alert logic and nothing to merge.
- One key, generated on the first start. The port is open only on `127.0.0.1`; Tailscale gives HTTPS from outside.
- Ideas: the phone owns the text, the server owns the status and the reply.

## Consequences

- An alert comes when the phone asks the server (at best every hour), not at the moment the price drops.
- `SearchQuery.matches`, the rest after a refusal and the Ryanair parser exist twice. Shared fixtures keep them in step.
