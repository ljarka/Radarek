# 0014 — Places to stay as a separate part of the app

**Status:** accepted for a separate branch (the owner approved the screens and the keeping of prices on 2027-01-01)  
**Deciders:** owner, Claude  
**Date:** 2027-01-01  

## Context

The owner wants to watch prices of stays in Poland by region, never joined with flights. Blue Pillow
([docs](https://b2a.bluepillow.com/docs)) gives prices of Booking, Expedia, Agoda and others for free, with a key that needs
no account. Its terms allow personal use, forbid programs that copy the service and do not mention storing prices. The owner
read this and decided to keep the prices and accept that the key may be blocked.

## Decision

1. **Two parts of one app:** Loty and Noclegi, each with Okazje, Szukaj and Obserwowane. No screen joins them.
2. **A replaceable source:** `StaySource` in `server/radarek/stays.py` has two questions. Prices of two sources are never mixed.
3. **What is kept:** one price a day for a place, day of arrival and party; the last deals of each region; what is
   watched. Prices of past stays are deleted. Answers to searches live in memory for 15 minutes.
4. **One look a day** at 12 regions, 8 weekends, two people: about 1200 requests out of the 60,000 allowed. Never more than
   80 a minute (120 allowed) and 4000 a day.
5. **A blocked key ends the questions** until the owner runs `start.sh --stays` again. The app says so, collected prices and
   flights keep working, and the server never makes a second key.
6. **A deal** is 20% under the median of at least 14 earlier days of the same place and dates, or the lowest so far and 10%
   under it. Without such history: 20% under the median of at least 5 similar places (same kind, rating within half a point,
   price at most twice as high or low, 10 or 30 km). Always rated 4.5 or more by at least 10 people.
7. **Reviews:** a button opens the place in Google Maps. Nothing is taken from Google.

## Alternatives considered

- Nuitée: its terms forbid storing; on hold. Others: see the owner's notes in the project.
- Asking from the phone: the history needs a server that runs every day.
- An image library in the app: photos need only a small loader with a cache in memory.

## Consequences

- At most 21 places come back for one question and big areas are answered around their middle, so a region is asked in boxes
  of 45 km and no list is complete.
- Ratings in lists are coarse (4, 4.5, 5 out of 5). The screen of one place shows a finer one.
- Photos are loaded from the sites that own them, so they see the phone's address.
- `EXPERIMENTAL` until the owner compares a few prices with Booking.
