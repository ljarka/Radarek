#!/usr/bin/env python3
"""Asks Travelpayouts (Aviasales Data API) what it knows about flights from Poznań, Warsaw and Berlin.

A test before it becomes a source: which airlines have prices, is Wizz Air among them, how old the prices are.
Run on the server:  python3 server/tools/check_travelpayouts.py
The token is typed in without being shown, goes only to api.travelpayouts.com in a header and is not saved.
Documentation: https://support.travelpayouts.com/hc/en-us/articles/203956163
"""

import getpass
import json
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from collections import defaultdict
from datetime import date, datetime, timezone
from statistics import median

API = "https://api.travelpayouts.com/aviasales/v3/"
ORIGINS = ("POZ", "WAW", "WMI", "BER")
NAMES = {"W6": "Wizz Air", "W4": "Wizz Air Malta", "W9": "Wizz Air UK", "FR": "Ryanair", "LO": "LOT", "U2": "easyJet",
         "EW": "Eurowings", "LH": "Lufthansa", "KL": "KLM", "SK": "SAS", "DY": "Norwegian", "D8": "Norwegian"}
WIZZ = {"W6", "W4", "W9", "5W"}
MONTHS = 3
UTC = timezone.utc  # not datetime.UTC: the script runs on whatever Python the server has


class Refused(Exception):
    pass


def ask(method, token, **params):
    request = urllib.request.Request(
        f"{API}{method}?{urllib.parse.urlencode(params)}",
        headers={"X-Access-Token": token, "Accept": "application/json", "User-Agent": "Radarek/0.4"},
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as answer:
            body = json.load(answer)
    except urllib.error.HTTPError as error:
        if error.code in (401, 403):
            raise Refused(f"Token odrzucony (HTTP {error.code}). Sprawdź, czy skopiował się cały.") from None
        return [], f"HTTP {error.code}"
    except (OSError, ValueError) as error:
        return [], type(error).__name__
    if not isinstance(body, dict) or not body.get("success") or not isinstance(body.get("data"), list):
        return [], str(body.get("error") or "nieznana odpowiedź")[:80] if isinstance(body, dict) else "nieznana odpowiedź"
    return body["data"], None


def coming_months(today):
    return [f"{today.year + (today.month - 1 + i) // 12}-{(today.month - 1 + i) % 12 + 1:02}" for i in range(MONTHS)]


def collect(token, today, ask=ask, pause=0.2):
    """Direct flights by the airport they leave from, ages of prices in hours, and what went wrong."""
    flights, ages, problems = defaultdict(dict), defaultdict(list), defaultdict(int)
    for origin in ORIGINS:
        for month in coming_months(today):
            for one_way in ("true", "false"):
                found, problem = ask("prices_for_dates", token, origin=origin, departure_at=month, one_way=one_way,
                                     direct="true", market="pl", currency="pln", limit=1000, sorting="price")
                if problem:
                    problems[problem] += 1
                for flight in found:
                    # The API may answer for a whole city: Chopin and Modlin are one Warsaw.
                    airport = flight.get("origin_airport") or flight.get("origin")
                    key = (one_way, flight.get("airline"), flight.get("destination_airport"),
                           flight.get("departure_at"), flight.get("return_at"))
                    flights[airport][key] = flight
                time.sleep(pause)
        latest, problem = ask("get_latest_prices", token, origin=origin, period_type="year",
                              beginning_of_period=str(today.year if today.month < 12 else today.year + 1),
                              market="pl", currency="pln", group_by="directions")
        if problem:
            problems[problem] += 1
        for price in latest:
            try:
                at = datetime.fromisoformat(str(price.get("found_at")).replace("Z", "+00:00"))
            except ValueError:
                continue
            at = at if at.tzinfo else at.replace(tzinfo=UTC)
            ages[origin].append((datetime.now(UTC) - at).total_seconds() / 3600)
    return flights, ages, problems


def describe(flight):
    dates = str(flight.get("departure_at"))[:10]
    if flight.get("return_at"):
        dates += f" / {str(flight['return_at'])[:10]}"
    kind = "w obie strony" if flight.get("return_at") else "w jedną stronę"
    return (f"{flight.get('origin_airport')}-{flight.get('destination_airport')} {dates} "
            f"{flight.get('airline')}{flight.get('flight_number')} {flight.get('price')} zł {kind}")


def report(flights, ages, problems):
    lines = ["", "=== Travelpayouts, loty bezpośrednie na najbliższe 3 miesiące ==="]
    wizz = []
    for origin in ORIGINS:
        by_airline = defaultdict(list)
        for (one_way, airline, *_), flight in flights.get(origin, {}).items():
            by_airline[airline].append((one_way, flight))
        lines.append(f"\n{origin}:" + ("" if by_airline else " brak cen"))
        for airline, found in sorted(by_airline.items(), key=lambda item: -len(item[1])):
            places = {flight.get("destination_airport") for _, flight in found}
            single = sum(one_way == "true" for one_way, _ in found)
            lines.append(f"  {NAMES.get(airline, airline)} ({airline}): {single} w jedną stronę, "
                         f"{len(found) - single} w obie, kierunków {len(places)}")
            if airline in WIZZ:
                wizz += [flight for _, flight in found]
        if ages.get(origin):
            old = ages[origin]
            lines.append(f"  wiek cen: zwykle {median(old):.0f} h, najstarsza {max(old):.0f} h (próbka {len(old)})")
    if wizz:
        verdict = f"TAK, {len(wizz)} lotów. Do porównania z wizzair.com:"
    elif any(flights.values()):
        verdict = "NIE, żadnej ceny"
    else:
        verdict = "nie wiadomo, nie przyszła żadna cena"
    lines.append(f"\nWizz Air: {verdict}")
    lines += [f"  {describe(flight)}" for flight in sorted(wizz, key=lambda f: f.get("price") or 0)[:5]]
    if problems:
        lines.append("\nProblemy: " + ", ".join(f"{problem} ({count}x)" for problem, count in problems.items()))
    sample = next((flight for found in flights.values() for flight in found.values()), None)
    if sample:
        lines.append("\nPola odpowiedzi: " + ", ".join(sorted(sample)))
    lines.append("=== koniec, token nie został zapisany ===")
    return "\n".join(lines)


def main():
    token = getpass.getpass("Wklej token Travelpayouts i naciśnij Enter (nie będzie widoczny): ").strip()
    if not token:
        sys.exit("Brak tokenu.")
    print("Sprawdzam, to potrwa około minuty...")
    try:
        print(report(*collect(token, date.today())))
    except Refused as refused:
        sys.exit(str(refused))


if __name__ == "__main__":
    main()
