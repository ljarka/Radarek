#!/usr/bin/env python3
"""Writes AirportSizes.kt: airports of AirportPoints.kt from the largest, by passengers a year.

Run after adding an airport to World.kt and running build.js:  python3 scripts/world-map/airport-sizes.py
Source: Wikidata, property P3872 "patronage" (CC0). The newest full year from 2022 counts; without one 2019, as the
last year before the pandemic, then any other, then a number without a date. Without any number an airport goes last.
"""

import json
import re
import urllib.parse
import urllib.request
from pathlib import Path

MODEL = Path(__file__).parents[2] / "core/model/src/main/kotlin/com/github/ljarka/radarek/core/model"
QUERY = """SELECT ?iata ?passengers ?date ?precision WHERE {
  VALUES ?iata { %s }
  ?airport wdt:P238 ?iata ; p:P3872 ?statement .
  ?statement ps:P3872 ?passengers .
  OPTIONAL { ?statement pqv:P585 [ wikibase:timeValue ?date ; wikibase:timePrecision ?precision ] }
}"""


WHOLE_YEAR = "9"  # precision of a date in Wikidata; many airports also have a number for every month


def ask(codes):
    query = QUERY % " ".join(f'"{code}"' for code in codes)
    request = urllib.request.Request(
        "https://query.wikidata.org/sparql",
        data=urllib.parse.urlencode({"query": query, "format": "json"}).encode(),
        headers={"User-Agent": "airport-size-script/1.0"},
    )
    with urllib.request.urlopen(request, timeout=60) as answer:
        return json.load(answer)["results"]["bindings"]


def size(years):
    """Counts of one year can cover a part of the passengers, so the highest one of the year is taken."""
    recent = [year for year in years if year >= 2022]
    year = max(recent) if recent else 2019 if 2019 in years else max(years, default=None)
    return years.get(year, 0)


def main():
    codes = re.findall(r"\b([A-Z]{3}) -?\d", (MODEL / "AirportPoints.kt").read_text())
    years = {code: {} for code in codes}
    for row in ask(codes):
        if row.get("precision", {}).get("value", WHOLE_YEAR) != WHOLE_YEAR:
            continue
        own, year = years[row["iata"]["value"]], int(row["date"]["value"][:4]) if "date" in row else 0
        own[year] = max(own.get(year, 0), float(row["passengers"]["value"]))
    sizes = {code: size(own) for code, own in years.items()}
    order = sorted(codes, key=lambda code: -sizes[code])
    print("without a number:", [code for code in codes if not sizes[code]])
    print([(code, round(sizes[code] / 1e6, 1)) for code in order])
    lines = [" ".join(order[i:i + 24]) for i in range(0, len(order), 24)]
    text = ' " +\n                "'.join(lines)
    (MODEL / "AirportSizes.kt").write_text(f'''package com.github.ljarka.radarek.core.model

/** Airports from the largest, by passengers a year (Wikidata). Written by scripts/world-map/airport-sizes.py. */
object AirportSizes {{
    private val places: Map<String, Int> =
        (
            "{text}"
            ).split(' ').withIndex().associate {{ (place, code) -> code to place }}

    val known: Set<String> get() = places.keys

    /** Airports of dangerous countries go last, so that a choice of a continent does not take them first. */
    fun largestFirst(airports: Collection<String>): List<String> =
        airports.sortedWith(compareBy({{ it in TravelWarnings.airports }}, {{ places[it] ?: Int.MAX_VALUE }}))
}}
''')


if __name__ == "__main__":
    main()
