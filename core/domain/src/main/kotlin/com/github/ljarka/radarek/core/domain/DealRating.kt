package com.github.ljarka.radarek.core.domain

enum class DealLevel {
    GREAT,
    GOOD,
    FAIR,
    HIGH,

    /** Too few prices to say anything. */
    UNKNOWN,
}

/**
 * How attractive a price looks next to the prices of the same route and trip length from the last
 * 60 days. [samples] of [neededSamples] says how much it rests on; below that it is only a hint.
 */
data class DealRating(
    val level: DealLevel,
    val price: Double,
    val median: Double?,
    val lowest: Double?,
    val highest: Double?,
    val samples: Int,
    val neededSamples: Int,
) {
    val certain: Boolean get() = samples >= neededSamples
    val dropPct: Double? get() = median?.let { dropVsMedianPct(price, it) }

    /** Nothing cheaper was recorded, and there was enough to compare with. */
    val isLowest: Boolean get() = certain && lowest != null && price <= lowest

    companion object {
        const val GREAT_DROP_PCT = 25.0
        const val GOOD_DROP_PCT = 10.0

        /** With fewer prices not even an uncertain rating is given. */
        const val HINT_SAMPLES = 4

        fun of(price: Double, history: List<Double>, neededSamples: Int): DealRating {
            val median = median(history).takeIf { history.size >= HINT_SAMPLES }
            val drop = median?.let { dropVsMedianPct(price, it) }
            val level = when {
                drop == null -> DealLevel.UNKNOWN
                drop >= GREAT_DROP_PCT -> DealLevel.GREAT
                drop >= GOOD_DROP_PCT -> DealLevel.GOOD
                drop > -GOOD_DROP_PCT -> DealLevel.FAIR
                else -> DealLevel.HIGH
            }
            return DealRating(
                level = level,
                price = price,
                median = median,
                lowest = history.minOrNull(),
                highest = history.maxOrNull(),
                samples = history.size,
                neededSamples = neededSamples,
            )
        }
    }
}
