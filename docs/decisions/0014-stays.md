# 0014 — Places to stay as a separate part of the app

**Status:** accepted for a separate branch (the owner approved the screens and the keeping of prices on 2027-01-01)  
**Deciders:** owner, Claude  
**Date:** 2027-01-01  

## Context

The owner wants to watch prices of stays in Poland by region, never joined with flights. Two services fit.
One gives prices of Booking, Expedia, Agoda and others for free, with a key that needs no account. Its terms allow personal
use, forbid programs that copy the service and do not mention storing prices. The other knows more places and finer ratings,
but its terms forbid storing prices and joining its data with other sources. The owner read this, decided to keep the prices
of the first one and to show its history next to live prices of the second, and accepts that a key may be blocked.

## Decision

1. **Two parts of one app:** Loty and Noclegi, each with Okazje, Szukaj and Obserwowane. No screen joins them.
2. **Replaceable sources:** `StaySource` in `server/radarek/stays.py` gives deals, history and watched places. An optional
   `LiveStaySource` answers the owner's searches first; when it fails or is missing, the other one does, and the app says so.
   One list never mixes prices of two sources, and every price says where it is from.
3. **No services in the repository:** their names, addresses and keys are set on the server (`start.sh --stays`).
4. **Live prices are never stored.** When such a place is opened, the server looks for the same one in the source with the
   history, by position (250 m) and name (`stay_match.py`). In doubt there is no history. Only the found place can be watched.
5. **What is kept:** one price a day for a place, day of arrival and party; the last deals of each region; what is
   watched. Prices of past stays are deleted. Answers to searches live in memory for 15 minutes.
6. **One look a day** at 12 regions, 8 weekends, two people: about 1200 requests out of the 60,000 allowed. Never more than
   80 a minute (120 allowed) and 4000 a day.
7. **A blocked key ends the questions** until the owner runs `start.sh --stays` again. The app says so, collected prices and
   flights keep working, and the server never makes a second key.
8. **A deal** is 20% under the median of at least 14 earlier days of the same place and dates, or the lowest so far and 10%
   under it. Without such history: 20% under the median of at least 5 similar places (same kind, rating within half a point,
   price at most twice as high or low, 10 or 30 km). Always rated 4.5 or more by at least 10 people.
9. **Areas:** 12 regions that people go to are looked at every day. The rest of Poland is 8 big regions and some cities, only
   for searching (up to 5 at once), so the map has no holes and the daily look stays small. The shapes join counties from
   OpenStreetMap.
10. **Reviews:** a button opens the place in Google Maps. Nothing is taken from Google.

## Alternatives considered

- Keeping prices of the live service too: its terms forbid it.
- Asking from the phone: the history needs a server that runs every day.
- An image library in the app: photos need only a small loader with a cache in memory.

## Consequences

- At most 21 places come back for one question and big areas are answered around their middle, so a region is asked in boxes
  of 45 km and no list is complete.
- Ratings in lists are coarse (4, 4.5, 5 out of 5). The screen of one place shows a finer one.
- Photos are loaded from the sites that own them, so they see the phone's address.
- The live service sells only through its own interface, so its prices have no page to open. The app opens an offer of the
  twin, or a search in Google.
- A region with more than 3000 places is searched only among the most reviewed.
- `EXPERIMENTAL` until the owner compares a few prices with Booking.
