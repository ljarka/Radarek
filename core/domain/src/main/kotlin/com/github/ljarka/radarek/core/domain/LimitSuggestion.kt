package com.github.ljarka.radarek.core.domain

import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max

/**
 * A price limit for a watch rule that can really happen, but not every day. It rests on recorded prices only;
 * without any there is no suggestion.
 */
data class LimitSuggestion(
    val limit: Double,
    /** On how many different days prices were read, and on how many of them [limit] was enough. */
    val daysSeen: Int,
    val daysWithinLimit: Int,
    /** The median of the lowest prices of each day; null while there are too few days to know it. */
    val usual: Double?,
    val lowest: Double,
    val cheapestNow: Double?,
) {
    companion object {
        /** How far below today's cheapest price to wait while the usual price is not known yet. */
        const val FIRST_DROP_PCT = 10
        private const val OCCASIONAL_SHARE = 0.25
        private const val DROP = 1 - FIRST_DROP_PCT / 100.0

        /**
         * With enough days: the price that was reached on about every fourth day, and if prices hardly move, a tenth
         * below the usual one, but never less than the lowest seen. Before that: a tenth below the cheapest now.
         */
        fun from(points: List<PricePoint>, cheapestNow: Double?, zone: ZoneId): LimitSuggestion? {
            val lows = points.groupBy { it.at.atZone(zone).toLocalDate() }
                .map { (_, day) -> day.minOf { it.pricePln } }.sorted()
            val usual = median(lows).takeIf { lows.size >= DealRating.NEEDED_DAYS }
            val limit = when {
                usual != null -> {
                    val occasional = lows[ceil(lows.size * OCCASIONAL_SHARE).toInt() - 1]
                    val target = if (occasional > usual * DROP) max(lows.first(), usual * DROP) else occasional
                    ceil(target / step(target)) * step(target)
                }

                cheapestNow != null -> floor(cheapestNow * DROP / step(cheapestNow)) * step(cheapestNow)

                else -> return null
            }
            if (limit <= 0) return null
            return LimitSuggestion(
                limit = limit,
                daysSeen = lows.size,
                daysWithinLimit = lows.count { it <= limit },
                usual = usual,
                lowest = lows.firstOrNull() ?: limit,
                cheapestNow = cheapestNow,
            )
        }

        /** Round numbers, but not so round that a cheap flight loses its difference. */
        private fun step(price: Double): Double = if (price < 500) 5.0 else 10.0
    }
}
