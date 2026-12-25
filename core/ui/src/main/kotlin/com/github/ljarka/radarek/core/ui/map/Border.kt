package com.github.ljarka.radarek.core.ui.map

import androidx.compose.ui.geometry.Offset
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions

/** A line with the same land on the whole of each side; [other] is null at the sea and by land without flights. */
internal class Border(val zone: String?, val other: String?, val line: List<Offset>)

/** Lines between what one tap chooses on this level: around a whole continent, without its countries. */
internal fun List<Border>.around(level: MapLevel): List<Border> =
    filter { level.areaOf(it.zone) != level.areaOf(it.other) }

/** Lines around the [chosen] zones, also when only a part of a region is chosen. */
internal fun List<Border>.aroundChosen(level: MapLevel, chosen: Set<String>): List<Border> = filter {
    val one = it.zone in chosen
    val two = it.other in chosen
    one != two || (one && level.areaOf(it.zone) != level.areaOf(it.other))
}

/** Name of what a tap on [zone] chooses. Single airports are found by their country. */
private fun MapLevel.areaOf(zone: String?): String? =
    Regions.zones[zone]?.firstOrNull()?.let { Regions.on(kind ?: RegionKind.COUNTRY, it) }?.name

/** Neighbours share exactly the same points (scripts/world-map/build.js), so a common edge is found by its ends. */
internal fun bordersOf(lands: List<Land>): List<Border> {
    val points = HashMap<Offset, Int>()

    fun edge(a: Offset, b: Offset): Long {
        val one = points.getOrPut(a) { points.size }
        val two = points.getOrPut(b) { points.size }
        return minOf(one, two).toLong() shl Int.SIZE_BITS or maxOf(one, two).toLong()
    }

    val sides = HashMap<Long, MutableList<Int>>()
    lands.forEachIndexed { index, land ->
        land.outlines.forEach { ring ->
            ring.zipWithNext { a, b -> sides.getOrPut(edge(a, b)) { mutableListOf() }.add(index) }
        }
    }
    val borders = mutableListOf<Border>()
    lands.forEachIndexed { index, land ->
        land.outlines.forEach { ring ->
            var line = mutableListOf<Offset>()
            var beyond: String? = null

            fun finish() {
                if (line.isNotEmpty() && land.zone != beyond) borders += Border(land.zone, beyond, line)
                line = mutableListOf()
            }

            ring.zipWithNext { a, b ->
                val both = sides.getValue(edge(a, b))
                if (both.first() != index) {
                    finish() // the neighbour has drawn it
                } else {
                    val zone = both.firstOrNull { it != index }?.let { lands[it].zone }
                    if (zone != beyond) finish()
                    beyond = zone
                    if (line.isEmpty()) line += a
                    line += b
                }
            }
            finish()
        }
    }
    return borders
}
