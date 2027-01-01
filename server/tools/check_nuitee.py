#!/usr/bin/env python3
"""Asks Nuitée Connect (formerly LiteAPI) what it knows about places to stay in Zakopane, Gdańsk and Mazury.

A test before it becomes a source: how many places are there, are small guesthouses among them, are there ratings
and prices in złoty.
Run on the server:  python3 server/tools/check_nuitee.py
Uses at most 34 requests and books nothing. The key is typed in without being shown, goes only to api.liteapi.travel in
a header and is not saved; nothing of the answers is saved either.
Documentation: https://docs.nuitee.com/reference/overview
"""

import getpass
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import Counter
from datetime import date, timedelta
from statistics import median

API = "https://api.liteapi.travel/v3.0"
# Name, latitude, longitude, radius in metres.
AREAS = (("Zakopane i okolica", 49.299, 19.949, 15_000), ("Gdańsk", 54.352, 18.646, 12_000),
         ("Mazury (Mikołajki, Giżycko, Mrągowo)", 53.870, 21.580, 35_000))
MOST_PLACES, BATCH, NIGHTS, GOOD = 1000, 200, 2, 8.5
SMALL = ("pensjonat", "willa", "villa", "apartament", "apartment", "pokoje", "pokój", "dom ", "domek", "domki", "gościn",
         "agrotur", "siedlisko", "kwatera", "chata", "guest house", "guesthouse", "hostel", "zajazd", "noclegi")


class Refused(Exception):
    pass


def ask(path, key, body=None, retry=True):
    """The answer and what went wrong; one of them is None."""
    request = urllib.request.Request(
        API + path, data=None if body is None else json.dumps(body).encode(),
        headers={"X-API-Key": key, "Content-Type": "application/json", "Accept": "application/json",
                 "User-Agent": "stay-price-check/1.0"},
    )
    try:
        with urllib.request.urlopen(request, timeout=60) as answer:
            if answer.status == 204:  # documented: no rooms
                return {"data": []}, None
            found = json.load(answer)
    except urllib.error.HTTPError as error:
        if error.code in (401, 403):
            raise Refused(f"Nuitée odrzuciła klucz (HTTP {error.code}). Sprawdź, czy skopiował się cały.") from None
        if error.code in (429, 503) and retry:
            time.sleep(5)
            return ask(path, key, body, retry=False)
        return None, f"HTTP {error.code}"
    except (OSError, ValueError) as error:
        return None, type(error).__name__
    return (found, None) if isinstance(found, dict) else (None, "nieznana odpowiedź")


def rows(answer):
    found = (answer or {}).get("data")
    return [row for row in found if isinstance(row, dict)] if isinstance(found, list) else []


def weekends(today):
    """A Friday in about a month and one in about five months."""
    friday = today + timedelta(days=(4 - today.weekday()) % 7)
    return friday + timedelta(weeks=5), friday + timedelta(weeks=22)


def cheapest(hotel):
    """Price of the whole stay and its currency, or None."""
    found = []
    for room in hotel.get("roomTypes") or []:
        for rate in room.get("rates") or []:
            for total in (rate.get("retailRate") or {}).get("total") or []:
                if total.get("amount"):
                    found.append((float(total["amount"]), str(total.get("currency"))))
    return min(found, default=None)


def number(value):
    return float(value) if isinstance(value, (int, float)) and value > 0 else None


def collect(key, today, ask=ask, pause=0.4):
    result = {"areas": [], "fields": [], "problems": Counter(), "asked": 0}

    def question(label, path, body=None):
        result["asked"] += 1
        answer, problem = ask(path, key, body)
        if problem:
            result["problems"][f"{label}: {problem}"] += 1
        time.sleep(pause)
        return answer

    types = {str(row.get("id")): str(row.get("name")) for row in rows(question("rodzaje obiektów", "/data/hotelTypes"))}
    for name, latitude, longitude, radius in AREAS:
        query = urllib.parse.urlencode({"countryCode": "PL", "latitude": latitude, "longitude": longitude,
                                        "radius": radius, "limit": MOST_PLACES})
        answer = question(f"lista, {name}", f"/data/hotels?{query}")
        places = {str(row["id"]): row for row in rows(answer) if row.get("id") and not row.get("deletedAt")}
        result["fields"] = result["fields"] or sorted(next(iter(places.values()), {}))
        area = {"name": name, "known": answer is not None, "places": places, "types": types, "stays": []}
        ids = list(places)[:MOST_PLACES]
        for day in weekends(today):
            stay = {"from": day, "prices": {}, "complete": True}
            for start in range(0, len(ids), BATCH):
                answer = question(f"ceny, {name}", "/hotels/rates", {
                    "hotelIds": ids[start:start + BATCH], "checkin": str(day), "checkout": str(day + timedelta(days=NIGHTS)),
                    "occupancies": [{"adults": 2}], "currency": "PLN", "guestNationality": "PL",
                    "maxRatesPerHotel": 1, "limit": BATCH, "timeout": 12})
                stay["complete"] = stay["complete"] and answer is not None
                for row in rows(answer):
                    price = cheapest(row)
                    if price and str(row.get("hotelId")) in places:
                        stay["prices"][str(row["hotelId"])] = price
            area["stays"].append(stay)
        result["areas"].append(area)
    return result


def is_small(place):
    name = f"{place.get('name')} ".lower()
    return any(word in name for word in SMALL)


def describe_area(area):
    places = area["places"]
    lines = ["", f"--- {area['name']} ---"]
    if not area["known"]:
        return [*lines, "  nie wiadomo, lista nie przyszła"]
    count = len(places)
    more = " (może być więcej, to limit zapytania)" if count >= MOST_PLACES else ""
    lines.append(f"  Obiekty: {count}{more}")
    if not count:
        return lines
    small = {key for key, place in places.items() if is_small(place)}
    lines.append(f"  Po nazwie wygląda na pensjonat, willę, apartament itp.: {len(small)}")
    kinds = Counter(area["types"].get(str(place.get("hotelTypeId")), f"typ {place.get('hotelTypeId')}") for place in places.values())
    lines.append("  Rodzaje: " + ", ".join(f"{kind} {many}" for kind, many in kinds.most_common(7)))
    rated = [rating for place in places.values() if (rating := number(place.get("rating")))]
    lines.append(f"  Z oceną: {len(rated)}" + (f", ocena od {GOOD}: {sum(rating >= GOOD for rating in rated)}" if rated else ""))
    for stay in area["stays"]:
        prices = stay["prices"]
        part = "" if stay["complete"] else ", część zapytań się nie udała"
        lines.append(f"  {stay['from']}, {NIGHTS} noce, 2 osoby: cena w {len(prices)} z {count}, "
                     f"w tym małych {len(small & prices.keys())}{part}")
        if not prices:
            continue
        for currency in sorted({money for _, money in prices.values()}):
            nights = [amount / NIGHTS for amount, money in prices.values() if money == currency]
            lines.append(f"    za noc: od {min(nights):.0f}, zwykle {median(nights):.0f} {currency}")
        good = sorted((price, key) for key, price in prices.items() if (number(places[key].get("rating")) or 0) >= GOOD)
        for (amount, currency), key in good[:3]:
            place = places[key]
            where = f", {place['city']}" if place.get("city") else ""
            lines.append(f"    {place.get('name')}{where}, ocena {place['rating']}: {amount:.0f} {currency} za {NIGHTS} noce")
    return lines


def report(result):
    lines = ["", f"=== Nuitée, zapytań: {result['asked']} ==="]
    for area in result["areas"]:
        lines += describe_area(area)
    if result["fields"]:
        lines += ["", "Pola jednego obiektu: " + ", ".join(result["fields"])]
    if result["problems"]:
        lines += ["", "Problemy:"] + [f"  {problem} ({many}x)" for problem, many in result["problems"].items()]
    lines.append("=== koniec, klucz nie został zapisany ===")
    return "\n".join(lines)


def main():
    key = getpass.getpass("Wklej klucz Nuitée i naciśnij Enter (nie będzie widoczny): ").strip()
    if not key:
        sys.exit("Brak klucza.")
    if not key.isascii() or not key.isprintable():
        sys.exit("To nie wygląda na klucz. Skopiuj go jeszcze raz.")
    print("Sprawdzam, to potrwa kilka minut...")
    try:
        print(report(collect(key, date.today())))
    except Refused as refused:
        sys.exit(str(refused))


if __name__ == "__main__":
    main()
