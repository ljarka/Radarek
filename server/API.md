# Server API, version 1

JSON over HTTP. Every request needs `Authorization: Bearer <key>`; otherwise the answer is 401.
Shapes are those of `:core:model` in the app; examples are in `core/sources/src/test/resources/server/`.
A wrong body gives 400 with `{"error": "..."}`.

| Request | Body | Answer |
|---|---|---|
| `GET /v1/health` | | `{version, sources: [{id, name, trust, enabled, lastStatus}]}` |
| `PUT /v1/queries` | `{queries: [SearchQuery]}` | `{accepted, rejected: [{index, error}]}`. Replaces the searches repeated around the clock (up to 200) |
| `POST /v1/search` | `SearchQuery` | `{offers: [FlightOffer], runs: [SourceRun]}`, asked now; may take minutes |
| `GET /v1/changes?after=<cursor>` | | `{offers, runs, next, hasMore}`: everything recorded after the cursor |
| `POST /v1/ideas` | `{ideas: [Idea]}`, only the changed ones | `{ideas: [Idea]}`, all of them |

- **Cursor:** opaque text. Without `after` the answer starts from the oldest kept record. Ask again with `next`
  while `hasMore`. A cursor from a deleted database starts from the beginning.
- **Prices** are in PLN. `originalPrice` and `originalCurrency` are set when the airline used another currency.
  An unchanged price is recorded again only after 12 hours. Prices are kept for 60 days, runs for 14.
- **Another way back:** `returnFrom` and `returnTo` are set when it starts or ends at another airport. It is then a
  ticket of its own with `returnBookingUrl`. Only searches with `openJaw` get such trips.
- **Ideas:** the phone decides about `text` (up to 4000 characters) and `deleted`, the server about `status` and
  `reply`. An idea new to this server keeps the status and reply it comes with, so a move to another server loses nothing.
- **Changing the API:** new optional fields are fine. Anything else needs `/v2`, because the app and the server
  are updated separately.
