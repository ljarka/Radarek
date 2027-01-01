# Requirements

The product source of truth. Change it first when the product changes.

## Product

Radarek is a private Android app for one person who looks for cheap flights, mostly short trips from Poznań (POZ),
Warsaw (WAW, WMI) and Berlin (BER). The interface is in Polish, prices are in PLN.

## Features

1. **Loty, Szukaj:** many departure airports; chosen airports, countries, regions, archipelagos, continents, own groups
   ("Ciepła Europa") or any destination; flexible dates (months ahead, length of stay, weekdays) or exact ones; hours of
   departure there and back; a way back from a neighbouring airport or to another home airport; filters; sorting by
   price, price with baggage and biggest drop below the median; saved searches. A search takes up to 30 departure airports: areas give their largest
   ones. Countries with the highest warning of the
   Polish foreign ministry can be chosen, and their warning stands next to the weather with its date. When all destinations are over
   5500 km away, flights with a change are included. The form shows the typical weather of the dates. Results are grouped by destination under a map with prices. Watch rules can do the same.
2. **Loty, Okazje:** exceptionally cheap trips that the server finds by itself from the home airports: at least 30% below
   the usual price of the route, or the lowest so far, after 7 days of readings. Earlier only "cheap compared with other
   destinations", and it says so ([ADR 0009](decisions/0009-deals-and-route-history.md)).
3. **Historia cen trasy:** the lowest price of a route day by day, the usual price and the cheapest dates now.
4. **Every flight shows:** price, price with a flat baggage fee, source and time of the reading, a suggested rating
   with a reason ("świetna cena, 34% poniżej mediany"), and a star that adds it to the favourites. With little history
   the rating says it is uncertain.
5. **Loty, Obserwowane:** favourites with note, status and target price; watch rules, also for any destination.
6. **Szczegóły:** price chart with median and threshold, lowest price, change, link to the airline, price typed by hand.
7. **Alerty** (under the bell)**:** notifications about deals (high importance) and broken sources (low), 48 h cooldown except for a further
   drop of 10%, median condition from 10 readings, muting. Without a rule: at most one exceptional deal a day from the
   server, at least 30% below the usual price, a destination again after 7 days; silent between 22 and 8.
8. **Ustawienia i źródła:** sources with trust and last run, check interval, Wi-Fi only, baggage fees and club discounts, server address and
   key, export and import of rules, test data, test notification.
9. **Pomysły:** ideas for the app are written in the app, stored on the server and answered there.
10. **Server:** looks for deals and checks prices around the clock in Docker, on the owner's computer or a VPS.
11. **Updates:** GitHub releases installed through Obtainium.
12. **Noclegi:** places to stay in Poland, fully apart from flights. The server looks every day at 12 regions and the coming
    8 weekends for two people: map with the lowest price of each region, deals, cheap weekends of a region. Search in up to
    5 regions or cities for any dates and party, with filters. One place: offers of many sites, history of its price,
    similar places nearby, reviews in Google Maps. Regions and places can be watched
    ([ADR 0014](decisions/0014-stays.md)).

## Rules

- No invented endpoints and no pretending that one works ([ADR 0006](decisions/0006-honest-flight-sources.md)).
- No hidden or heavy browser on the phone. Tests never touch the network.
- Made-up prices are marked and never mixed with real ones.

## Out of scope

Booking and payments, accounts, several users, analytics.
