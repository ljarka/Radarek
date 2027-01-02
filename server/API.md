# Server API, version 1

JSON over HTTP. Every request needs `Authorization: Bearer <key>`; otherwise the answer is 401.
Shapes are those of `:core:model` in the app; examples are in `core/sources/src/test/resources/server/`.
A wrong body gives 400 with `{"error": "..."}`.

| Request | Body | Answer |
|---|---|---|
| `GET /v1/health` | | `{version, sources: [{id, name, trust, enabled, lastStatus}]}` |
| `PUT /v1/queries` | `{queries: [SearchQuery], home?: [airport]}` | `{accepted, rejected: [{index, error}]}`. Replaces the searches repeated around the clock (up to 200) |
| `POST /v1/search?wait=<seconds>` | `SearchQuery` | `{offers: [FlightOffer], runs: [SourceRun]}`, asked now; may take minutes, see below |
| `GET /v1/changes?after=<cursor>` | | `{offers, runs, next, hasMore}`: everything recorded after the cursor |
| `GET /v1/deals` | | `{checkedAt, origins, destinations, deals: [{offer, reason, usualPrice, daysSeen}], cheapest: [FlightOffer]}` |
| `GET /v1/routes/POZ/BGY` | | `{days: [{date, price}], usualPrice, trips: [FlightOffer]}`: the lowest price of each day and the trips of the last check |
| `GET /v1/stays/deals` | | `{source, checkedAt, regions, daysCollected, daysNeeded, deals: [Stay], weekends: [{area, checkIn, stay?}]}` |
| `POST /v1/stays/search?wait=<seconds>` | `{areas: [id], checkIn, nights, adults, children: [age]}`, up to 5 areas | `{source, instead?, stays: [Stay], checkedAt, error?}`, asked now; 202 as in a search of flights |
| `POST /v1/stays/places/<id>` | `{checkIn, nights, adults, children}` | `{stay?, offers, photos, similar, history: [{date, price}], checkedAt, source, twin?, error?}` |
| `PUT /v1/stays/watches` | `{watches: [{id, kind: PLACE, placeId, checkIn, ...} or {id, kind: AREA, area, minRating, ...}]}` | `{accepted, rejected}`. Replaces all of them |
| `GET /v1/stays/watched` | | `{source, watches: [{id, checkedAt, stay?, history}]}` |
| `POST /v1/ideas` | `{ideas: [Idea]}`, only the changed ones | `{ideas: [Idea]}`, all of them |

- **Cursor:** opaque text. Without `after` the answer starts from the oldest kept record. Ask again with `next`
  while `hasMore`. A cursor from a deleted database starts from the beginning.
- **Long searches:** with `wait` (up to 30) a search that is not ready answers 202 `{searching: true}` and goes on. Send
  the same query again to join it; a ready answer is kept for 5 minutes. Without `wait` the answer comes when it is ready.
- **Prices** are in PLN. `originalPrice` and `originalCurrency` are set when the airline used another currency.
  An unchanged price is recorded again only after 12 hours. Prices are kept for 60 days, runs for 14.
- **Deals:** without any rule the server asks for trips of 2 to 7 days in the next three months from each airport in
  `home` (POZ, WAW, WMI and BER until the app says otherwise). `reason`: `BELOW_USUAL` is at least 30% under
  the median of the last 60 days, `LOWEST_YET` is the lowest so far and at least 10% under it; both need 7 earlier
  days of the same source. `AMONG_CHEAPEST` has a shorter history and is only cheap next to other destinations. `cheapest` is for
  a day without deals. Prices older than 24 hours are left out; `checkedAt` is null when there are none.
- **Route history** is kept for 400 days and has only answers to that one question, so its days are comparable.
- **Another way back:** `returnFrom` and `returnTo` are set when it starts or ends at another airport. It is then a
  ticket of its own with `returnBookingUrl`. Only searches with `openJaw` get such trips.
- **Prices that are not live:** `foundOn` is the day such a price was seen (source `aviasales`), or null when not known.
- **Confirmed prices:** `sourceId` `ignav` is a live price that took the place of a cached one, or a far trip. In deals
  `usualPrice` is then still the usual cached price of the route.
- **Separate tickets:** only searches with `separateTickets` get trips with `sourceId` `combined` and a list `tickets`:
  `{sourceId, airline, origin, destination, departAt, arriveAt?, price, bookingUrl, foundOn?}` in order, times local.
  `price` is their sum. Changes need `directOnly: false` and named destinations, and take 3 to 12 hours. Older apps never ask.
- **Ideas:** the phone decides about `text` (up to 4000 characters) and `deleted`, the server about `status` and
  `reply`. An idea new to this server keeps the status and reply it comes with, so a move to another server loses nothing.
- **Stays:** `source` is `{id, name, status, history}`, with the name that the owner gave it; `BLOCKED_403` means that the key was refused and nothing is asked any more,
  `RATE_LIMITED_429` is a rest. `error` is `{status, message}` and may come together with a part of an answer. Without a
  source every address answers 409. Areas are in `radarek/stay_areas.json`; only those with `deals` have deals and can be
  watched, an unknown one is answered with 400. Prices are in PLN, ratings from 0 to 5 or null.
  `usualPerNight` is null until there are 14 earlier days. `reason`: `BELOW_USUAL`, `LOWEST_YET`, `BELOW_SIMILAR` or null.
- **Live prices of stays:** a source with `history: false` answers searches only. Its prices are never stored, its ids start
  with `live-` and cannot be watched. `instead` is this source when another one had to answer for it. Its place has a `twin`,
  `{source, stay?, offers, error?}`: the same place in the source with the history, looked up when the place is opened.
  `history` is then that of the twin. Without a sure match `twin.stay` is null.
- **Changing the API:** new optional fields are fine. Anything else needs `/v2`, because the app and the server
  are updated separately.
