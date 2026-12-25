# Requirements

The product source of truth. Change it first when the product changes.

## Product

Radarek is a private Android app for one person who looks for cheap flights, mostly short trips from Poznań (POZ),
Warsaw (WAW, WMI) and Berlin (BER). The interface is in Polish, prices are in PLN.

## Features

1. **Szukaj:** many departure airports; chosen airports, countries, regions, archipelagos, continents, own groups
   ("Ciepła Europa") or any destination; flexible dates (months ahead, length of stay, weekdays) or exact ones; hours of
   departure there and back; a way back from a neighbouring airport or to another home airport; filters; sorting by
   price, price with baggage and biggest drop below the median; saved searches. Watch rules can do the same.
2. **Every flight shows:** price, price with a flat baggage fee, source and time of the reading, a suggested rating
   with a reason ("świetna cena, 34% poniżej mediany"), and a star that adds it to the favourites. With little history
   the rating says it is uncertain.
3. **Zapisane:** favourites with note, status and target price; watch rules, also for any destination.
4. **Szczegóły:** price chart with median and threshold, lowest price, change, link to the airline, price typed by hand.
5. **Alerty:** notifications about deals (high importance) and broken sources (low), 48 h cooldown except for a further
   drop of 10%, median condition from 10 readings, muting.
6. **Ustawienia i źródła:** sources with trust and last run, check interval, Wi-Fi only, baggage fees and club discounts, server address and
   key, export and import of rules, test data, test notification.
7. **Pomysły:** ideas for the app are written in the app, stored on the server and answered there.
8. **Server:** checks prices around the clock in Docker, on the owner's computer or a VPS.
9. **Updates:** GitHub releases installed through Obtainium.

## Rules

- No invented endpoints and no pretending that one works ([ADR 0006](decisions/0006-honest-flight-sources.md)).
- No hidden or heavy browser on the phone. Tests never touch the network.
- Made-up prices are marked and never mixed with real ones.

## Out of scope

Booking and payments, accounts, several users, analytics.
