package com.github.ljarka.radarek.core.ui.map

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import com.github.ljarka.radarek.core.model.AirportGroup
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

    /** What a tap at [at] means; a finger covers everything within [reach] map units. Null for open sea. */
    internal fun pick(at: Offset, reach: Float, shapes: WorldShapes): AirportGroup? {
        val nearest = Places.airports.mapNotNull { code -> Places.point(code)?.let { code to it.onMap() } }
            .minBy { (_, point) -> (point - at).getDistance() }
            .takeIf { (_, point) -> (point - at).getDistance() <= reach }?.first
        if (kind == null) return nearest?.let { AirportGroup(it, listOf(it)) }
        // Small islands are not drawn at all or are thinner than a finger: their airport stands for them.
        val airport = shapes.landAt(at)?.zone?.let { Regions.zones[it] }?.firstOrNull() ?: nearest
        return airport?.let { Regions.on(kind, it) }
    }
}
