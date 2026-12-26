package com.github.ljarka.radarek.core.model

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_KM = 6371.0

/** Farther than Dubai, Cape Verde or Delhi, where a direct flight from Poland or Berlin is an exception. */
private const val FAR_KM = 5500.0
private const val HALF_CIRCLE = 180.0

/** The shortest way over the globe, in kilometres. */
fun GeoPoint.distanceTo(other: GeoPoint): Double {
    val north = (other.lat - lat).radians()
    val east = (other.lon - lon).radians()
    val half = sin(north / 2).pow(2) + cos(lat.radians()) * cos(other.lat.radians()) * sin(east / 2).pow(2)
    return 2 * EARTH_KM * asin(sqrt(half))
}

/** True when every destination is so far that a search for direct flights only would find next to nothing. */
val SearchQuery.isFar: Boolean
    get() {
        val from = origins.mapNotNull(Places::point)
        val to = destinations.mapNotNull(Places::point)
        return from.isNotEmpty() && to.isNotEmpty() && to.all { place -> from.all { it.distanceTo(place) > FAR_KM } }
    }

/** The same places, dates and hours without any filter. Far places keep flights with a change: there are hardly any others. */
fun SearchQuery.withoutFilters(): SearchQuery = copy(
    openJaw = false,
    separateTickets = false,
    directOnly = !isFar,
    maxPricePln = null,
    passengers = 1,
    airlines = emptySet(),
)

private fun Double.radians() = this * PI / HALF_CIRCLE
