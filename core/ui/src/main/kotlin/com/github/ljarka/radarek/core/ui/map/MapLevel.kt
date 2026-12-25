package com.github.ljarka.radarek.core.ui.map

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R

/** How much one tap on the map chooses. */
enum class MapLevel(@param:StringRes val title: Int, val kind: RegionKind?) {
    CONTINENT(R.string.map_continent, RegionKind.CONTINENT),
    REGION(R.string.map_region, RegionKind.REGION),
    COUNTRY(R.string.map_country, RegionKind.COUNTRY),
    AIRPORT(R.string.map_airport, null),
    ;

    /** Airports meant by a tap at [at]; a finger covers everything within [reach] map units. Empty for open sea. */
    internal fun pick(at: Offset, reach: Float, shapes: WorldShapes): List<String> {
        val nearest = Places.airports.mapNotNull { code -> Places.point(code)?.let { code to it.onMap() } }
            .minBy { (_, point) -> (point - at).getDistance() }
            .takeIf { (_, point) -> (point - at).getDistance() <= reach }?.first
        if (kind == null) return listOfNotNull(nearest)
        // Small islands are not drawn at all or are thinner than a finger: their airport stands for them.
        val airport = shapes.landAt(at)?.zone?.let { Regions.zones[it] }?.firstOrNull() ?: nearest
        return airport?.let { Regions.on(kind, it) }?.airports.orEmpty()
    }
}

/** All in when something was missing, all out when everything was chosen. */
internal fun List<String>.toggled(airports: List<String>): List<String> =
    if (containsAll(airports)) this - airports.toSet() else (this + airports).distinct()
