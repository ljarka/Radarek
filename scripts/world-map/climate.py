#!/usr/bin/env python3
"""Writes AirportClimate.kt and AirportClimateFar.kt (outside Europe): typical weather of every month at the airports of AirportPoints.kt.

Run after adding an airport to World.kt and running build.js:
  pip install zarr fsspec aiohttp requests numpy && python3 scripts/world-map/climate.py
Source: NASA POWER climatology 2001-2020 (public data), from its bucket on AWS Open Data. Temperatures are the coldest
and the warmest hour of an average day. One cell is about 50 km, so mountains and coasts are only roughly right.
"""

import re
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

import zarr

MODEL = Path(__file__).parents[2] / "core/model/src/main/kotlin/com/github/ljarka/radarek/core/model"
BUCKET = "https://nasa-power.s3.us-west-2.amazonaws.com"
MONTHS = 12


def sky(low, high, rain, cloud):
    if (low + high) / 2 <= 1:
        return "SNOW"
    if rain >= 5 and low >= 18:
        return "RAINY_SEASON"
    if rain >= 4:
        return "RAIN"
    if cloud < 60 or (high >= 22 and cloud < 72):
        return "SUN"
    return "CLOUDS"


def cells(name, variables, points):
    """Twelve months of every variable at the cell nearest to every point."""
    data = zarr.open_consolidated(f"{BUCKET}/{name}", mode="r")
    lats, lons = data["lat"][:], data["lon"][:]
    places = {code: (abs(lats - lat).argmin(), abs(lons - lon).argmin()) for code, (lat, lon) in points.items()}
    rows, columns = data[variables[0]].chunks[1:]

    def block(key):
        variable, row, column = key
        area = data[variable][:MONTHS, row * rows:(row + 1) * rows, column * columns:(column + 1) * columns]
        inside = [(c, y, x) for c, (y, x) in places.items() if (y // rows, x // columns) == (row, column)]
        return [(code, variable, area[:, y % rows, x % columns]) for code, y, x in inside]

    blocks = {(y // rows, x // columns) for y, x in places.values()}
    with ThreadPoolExecutor(16) as pool:
        found = pool.map(block, [(v, *b) for v in variables for b in blocks])
        return {(code, variable): months for part in found for code, variable, months in part}


def main():
    text = (MODEL / "AirportPoints.kt").read_text()
    points = {c: (float(a), float(o)) for c, a, o in re.findall(r"\b([A-Z]{3}) (-?[\d.]+) (-?[\d.]+)", text)}
    hours = [f"T2M_{hour:02}" for hour in range(24)]
    air = cells("merra2/temporal/power_merra2_climatology_temporal_utc.zarr", [*hours, "PRECTOTCORR"], points)
    clouds = cells("syn1deg/temporal/power_syn1deg_climatology_temporal_utc.zarr", ["CLOUD_AMT_DAY"], points)
    lines = []
    for code in points:
        months = []
        for month in range(MONTHS):
            day = [float(air[code, hour][month]) for hour in hours]
            low, high = min(day), max(day)
            kind = sky(low, high, float(air[code, "PRECTOTCORR"][month]), float(clouds[code, "CLOUD_AMT_DAY"][month]))
            letter = {"SNOW": "s", "RAINY_SEASON": "t", "RAIN": "r", "SUN": "o", "CLOUDS": "c"}[kind]
            months.append(f"{round(low)}{letter}{round(high)}")
        lines.append(f"{code} {' '.join(months)}")
    write(lines)


def write(lines):
    """Two files, because one would be over the limit of lines."""
    europe = set(re.findall(r'[",]([A-Z]{3}) ', (MODEL / "World.kt").read_text()))
    save("AirportClimate.kt", "AIRPORT_CLIMATE", "in Europe", [line for line in lines if line[:3] in europe])
    save("AirportClimateFar.kt", "AIRPORT_CLIMATE_FAR", "outside Europe", [line for line in lines if line[:3] not in europe])


def save(file, name, where, lines):
    body = ",\n".join(lines)
    (MODEL / file).write_text(f'''package com.github.ljarka.radarek.core.model

/**
 * Typical weather at the airports {where}, January to December: `lowest, sky, highest` of an average day in Celsius.
 * Sky: o sun, c clouds, r rain, t rainy season, s snow. NASA POWER 2001-2020, written by scripts/world-map/climate.py.
 */
internal val {name} = """
{body}
"""
''')


if __name__ == "__main__":
    main()
