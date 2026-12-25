package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.DayPrice
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** One recorded price, on the basis being compared (with or without baggage). */
data class PricePoint(val at: Instant, val pricePln: Double)

/** The median, or null for no values. An even number of values gives the mean of the middle two. */
fun median(values: List<Double>): Double? {
    if (values.isEmpty()) return null
    val sorted = values.sorted()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[middle] else (sorted[middle - 1] + sorted[middle]) / 2
}

/** How many percent [price] is below [median]; negative when it is above. */
fun dropVsMedianPct(price: Double, median: Double): Double = if (median <= 0) 0.0 else (median - price) / median * 100

data class PriceStats(
    val samples: Int,
    val median: Double?,
    val allTimeLow: Double?,
    val latest: Double?,
    /** Latest minus the reading before it; null with fewer than two readings. */
    val changeVsPrevious: Double?,
) {
    companion object {
        /** Prices older than this do not count towards the median. */
        val MEDIAN_WINDOW: Duration = Duration.ofDays(60)

        /** Median from the last 60 days; the all-time low from everything recorded. */
        fun from(points: List<PricePoint>, now: Instant): PriceStats {
            val ordered = points.sortedBy { it.at }
            val recent = ordered.filter { it.at >= now - MEDIAN_WINDOW }
            val latest = ordered.lastOrNull()?.pricePln
            val previous = ordered.getOrNull(ordered.size - 2)?.pricePln
            return PriceStats(
                samples = recent.size,
                median = median(recent.map { it.pricePln }),
                allTimeLow = ordered.minOfOrNull { it.pricePln },
                latest = latest,
                changeVsPrevious = if (latest != null && previous != null) latest - previous else null,
            )
        }
    }
}

/** The median of the lowest prices of the days before [today], or null while there are too few of them. */
fun usualPrice(days: List<DayPrice>, today: LocalDate): Double? {
    val since = today.minusDays(PriceStats.MEDIAN_WINDOW.toDays())
    val earlier = days.filter { it.date >= since && it.date < today }
    return median(earlier.map { it.price }).takeIf { earlier.size >= DealRating.NEEDED_DAYS }
}
