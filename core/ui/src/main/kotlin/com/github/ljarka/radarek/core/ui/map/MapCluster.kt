package com.github.ljarka.radarek.core.ui.map

import com.github.ljarka.radarek.core.model.AirportSizes

/** Airports too close to each other to be seen or tapped apart; drawn where the largest of them is. */
internal class MapCluster(val airports: List<MapAirport>) {
    val at get() = airports.first().at
    val chosen: Int = airports.count { it.chosen }

    /** `12`, or `3/12` when some of them are chosen. */
    val text: String get() = if (chosen in 1 until airports.size) "$chosen/${airports.size}" else "${airports.size}"
}

/** From this many dp for one map unit, about a country on the screen, every airport stands for itself. */
private const val APART_FROM = 11f
private const val TOGETHER_DP = 34f

/** Groups airports for a map with [dpPerUnit]. The largest airports collect the smaller ones around them. */
internal fun List<MapAirport>.clustered(dpPerUnit: Float): List<MapCluster> {
    if (dpPerUnit >= APART_FROM) return map { MapCluster(listOf(it)) }
    val reach = TOGETHER_DP / dpPerUnit
    val byCode = associateBy { it.code }
    var left = AirportSizes.largestFirst(byCode.keys).map(byCode::getValue)
    return buildList {
        while (left.isNotEmpty()) {
            val middle = left.first().at.onMap()
            val (near, far) = left.partition { (it.at.onMap() - middle).getDistance() <= reach }
            add(MapCluster(near))
            left = far
        }
    }
}
