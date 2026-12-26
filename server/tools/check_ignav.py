#!/usr/bin/env python3
"""Asks Ignav what it knows about flights from Poznań, Warsaw and Berlin.

A test before it becomes a source: which airlines are there, how fresh are the prices, do złoty and far
trips with changes work.
Run on the server:  python3 server/tools/check_ignav.py
Uses about 45 of the 1000 free requests. The key is typed in without being shown, goes only to ignav.com in a header
and is not saved.
Documentation: https://ignav.com/docs
"""

import getpass
import json
import sys
import time
import urllib.error
import urllib.request
from collections import defaultdict
from datetime import date, datetime, timedelta, timezone
from statistics import median

API = "https://ignav.com/api/fares/"
ORIGINS = ("POZ", "WAW", "WMI", "BER")
# LON and MIL mean every airport of the city, so one question covers low-cost and traditional airlines.
DIRECT = (("POZ", "LON"), ("POZ", "MIL"), ("POZ", "WAW"), ("WAW", "LON"), ("WAW", "MIL"), ("WMI", "LON"), ("WMI", "MIL"),
          ("BER", "LON"), ("BER", "MIL"), ("BER", "WAW"), ("BER", "BUD"))
DAYS_AHEAD = (30, 34)  # two different days of the week: not every route flies daily
# Home airports of other airlines, asked for one day: they show how wide the choice is.
HUBS = tuple((origin, hub) for origin in ("POZ", "WAW", "BER") for hub in ("FRA", "AMS", "PAR", "CPH", "IST", "ATH"))
FAR = (("POZ", "SYD"), ("WAW", "GRU"), ("BER", "SYD"))
FAR_DAYS_AHEAD, FAR_STAY = 75, 21
OUR_AIRLINES = {"Ryanair": {"FR", "RK", "RR", "AL"}, "Wizz Air": {"W6", "W4", "W9", "5W"}, "LOT": {"LO"}}
UTC = timezone.utc  # not datetime.UTC: the script runs on whatever Python the server has
STOP = {
    "api_key_required": "Klucz nie dotarł do Ignav.",
    "invalid_api_key": "Klucz odrzucony. Sprawdź, czy skopiował się cały.",
    "email_not_verified": "Najpierw potwierdź adres e-mail linkiem, który przysłał Ignav.",
    "billing_required": "Darmowe zapytania się skończyły.",
    "billing_blocked": "Ignav zablokował konto z powodu płatności.",
    "monthly_spend_limit_reached": "Osiągnięty miesięczny limit wydatków.",
}


class Refused(Exception):
    pass


def ask(method, key, retry=True, **body):
    """The answer and what went wrong; one of them is None."""
    request = urllib.request.Request(
        API + method, data=json.dumps(body).encode(), method="POST",
        headers={"X-Api-Key": key, "Content-Type": "application/json", "Accept": "application/json",
                 "User-Agent": "flight-price-check/1.0"},
    )
    try:
        with urllib.request.urlopen(request, timeout=60) as answer:
            found = json.load(answer)
    except urllib.error.HTTPError as error:
        try:
            code = str(json.load(error)["error"]["code"])[:60]
        except (OSError, ValueError, KeyError, TypeError):
            code = ""
        if code in STOP or error.code == 401:
            raise Refused(STOP.get(code, STOP["invalid_api_key"])) from None
        if error.code == 503 and retry:
            time.sleep(5)
            return ask(method, key, retry=False, **body)
        return None, f"HTTP {error.code} {code}".strip()
    except (OSError, ValueError) as error:
        return None, type(error).__name__
    return (found, None) if isinstance(found, dict) else (None, "nieznana odpowiedź")


def fares(answer):
    """Only real fares: Ignav may add a link with the price 0 and no flights."""
    return [fare for fare in (answer or {}).get("itineraries") or []
            if (fare.get("price") or {}).get("amount") and (fare.get("outbound") or {}).get("segments")]


def segments(fare):
    return [part for way in ("outbound", "inbound") for part in (fare.get(way) or {}).get("segments") or []]


def age_minutes(answer, now):
    try:
        at = datetime.fromisoformat(str(answer.get("observed_at")).replace("Z", "+00:00"))
    except ValueError:
        return None
    return (now - (at if at.tzinfo else at.replace(tzinfo=UTC))).total_seconds() / 60


def collect(key, today, ask=ask, pause=0.3):
    result = {"direct": defaultdict(list), "far": {}, "calendar": {}, "ages": [], "problems": defaultdict(list), "asked": 0}

    def question(label, method, **body):
        result["asked"] += 1
        answer, problem = ask(method, key, market="PL", **body)
        if problem:
            result["problems"][problem].append(label)
        else:
            age = age_minutes(answer, datetime.now(UTC))
            if age is not None:
                result["ages"].append(age)
        time.sleep(pause)
        return answer

    trips = [(route, ahead) for route in DIRECT for ahead in DAYS_AHEAD] + [(route, DAYS_AHEAD[0]) for route in HUBS]
    for (origin, destination), ahead in trips:
        day = str(today + timedelta(days=ahead))
        answer = question(f"{origin}-{destination} {day}", "one-way", origin=origin, destination=destination,
                          departure_date=day, max_stops=0)
        result["direct"][origin] += fares(answer)

    month = {"start": str(today + timedelta(days=30)), "end": str(today + timedelta(days=60))}
    for label, extra in (("w jedną stronę", {}), ("w obie, 4 dni", {"stay_days": 4})):
        answer = question(f"kalendarz {label}", "cheapest-dates", origin="POZ", destination="LON",
                          departure_date_range=month, max_stops=0, **extra)
        if answer is not None:
            result["calendar"][label] = [day for day in answer.get("dates") or [] if day.get("price")]

    out = today + timedelta(days=FAR_DAYS_AHEAD)
    for origin, destination in FAR:
        answer = question(f"{origin}-{destination}", "round-trip", origin=origin, destination=destination,
                          departure_date=str(out), return_date=str(out + timedelta(days=FAR_STAY)))
        if answer is not None:
            result["far"][f"{origin}-{destination}"] = fares(answer)
    return result


def amount(fare):
    return fare["price"]["amount"]


def price(fare):
    return f"{fare['price']['amount']} {fare['price'].get('currency')}"


def describe(fare):
    first = fare["outbound"]["segments"][0]
    sure = "" if fare["price"].get("status") == "verified" else ", cena niepotwierdzona"
    return (f"{first.get('departure_airport')}-{first.get('arrival_airport')} "
            f"{str(first.get('departure_time_local'))[:16].replace('T', ' ')} "
            f"{first.get('marketing_carrier_code')}{first.get('flight_number')} {price(fare)}{sure}")


def describe_far(fare):
    ways = [fare.get(way) or {} for way in ("outbound", "inbound")]
    airlines = sorted({str(part.get("marketing_carrier_name") or part.get("marketing_carrier_code"))
                       for part in segments(fare)})
    changes = "/".join(str(len(way.get("segments") or []) - 1) for way in ways if way.get("segments"))
    hours = "/".join(f"{way['duration_minutes'] / 60:.0f}" for way in ways if way.get("duration_minutes"))
    return f"{price(fare)}, {', '.join(airlines)}, przesiadki {changes}, godziny podróży {hours or '?'}"


def report(result):
    direct = result["direct"]
    every = [fare for found in direct.values() for fare in found]
    lines = ["", f"=== Ignav, zapytań: {result['asked']} ===", "", "Wszystkie linie, loty bezpośrednie na wybranych trasach:"]
    for origin in ORIGINS:
        by_airline = defaultdict(int)
        for fare in direct.get(origin, []):
            part = fare["outbound"]["segments"][0]
            by_airline[f"{part.get('marketing_carrier_name')} ({part.get('marketing_carrier_code')})"] += 1
        lines.append(f"  {origin}: " + (f"linii {len(by_airline)}" if by_airline else "brak lotów"))
        lines += [f"    {name}: lotów {count}" for name, count in sorted(by_airline.items(), key=lambda item: -item[1])]

    lines += ["", "Twoje linie (porównaj cenę ze stroną linii):"]
    for airline, codes in OUR_AIRLINES.items():
        found = sorted((fare for fare in every
                        if fare["outbound"]["segments"][0].get("marketing_carrier_code") in codes), key=amount)
        if found:
            starts = sorted({fare["outbound"]["segments"][0].get("departure_airport") for fare in found})
            lines.append(f"  {airline}: JEST, lotów {len(found)}, z {', '.join(map(str, starts))}")
            lines += [f"    {describe(fare)}" for fare in found[:2]]
        else:
            lines.append(f"  {airline}: " + ("nie widać na tych trasach" if every else "nie wiadomo, nie przyszedł żaden lot"))

    lines += ["", "Kalendarz POZ-Londyn, 31 dni jednym zapytaniem:"]
    for label, days in result["calendar"].items():
        cheapest = min(days, key=amount, default=None)
        lines.append(f"  {label}: ceny na {len(days)} dni" +
                     (f", najtaniej {cheapest.get('departure_date')} za {price(cheapest)}" if cheapest else ""))
    if not result["calendar"]:
        lines.append("  brak odpowiedzi")

    lines += ["", f"Daleko, w obie strony na {FAR_STAY} dni:"]
    for route, found in result["far"].items():
        lines.append(f"  {route}: " + (f"ofert {len(found)}, najtaniej {describe_far(min(found, key=amount))}"
                                       if found else "brak ofert"))
    if not result["far"]:
        lines.append("  brak odpowiedzi")

    everything = every + [fare for found in result["far"].values() for fare in found]
    if everything:
        currencies = sorted({str(fare["price"].get("currency")) for fare in everything})
        sure = sum(fare["price"].get("status") == "verified" for fare in everything)
        lines += ["", f"Waluta: {', '.join(currencies)}", f"Ceny potwierdzone według Ignav: {sure} z {len(everything)}"]
    if result["ages"]:
        lines.append(f"Wiek cen według Ignav: zwykle {median(result['ages']):.0f} min, najstarsza {max(result['ages']):.0f} min")
    if result["problems"]:
        lines += ["", "Problemy:"]
        lines += [f"  {problem} ({len(where)}x): {', '.join(where[:3])}" for problem, where in result["problems"].items()]
    lines.append("=== koniec, klucz nie został zapisany ===")
    return "\n".join(lines)


def main():
    key = getpass.getpass("Wklej klucz Ignav i naciśnij Enter (nie będzie widoczny): ").strip()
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
