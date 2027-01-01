package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.model.StayReason
import com.github.ljarka.radarek.core.model.StayWatch

enum class StaySort { DEAL, PRICE, RATING }

data class StayFilter(
    val maxPerNight: Double? = null,
    val minRating: Double = 0.0,
    val breakfast: Boolean = false,
    val freeCancellation: Boolean = false,
    val amenities: Set<StayAmenity> = emptySet(),
) {
    fun matches(stay: Stay): Boolean = (maxPerNight == null || (stay.perNight ?: Double.MAX_VALUE) <= maxPerNight) &&
        // A place without a rating is left out only when somebody asks for a rating.
        (minRating == 0.0 || (stay.rating ?: 0.0) >= minRating) &&
        (!breakfast || stay.breakfast) &&
        (!freeCancellation || stay.freeCancellation) &&
        stay.amenities.containsAll(amenities)
}

/** How much lower the price is than [Stay.similarPerNight], in percent; null without a comparison. */
fun Stay.belowSimilarPct(): Double? = similarPerNight?.let { similar -> perNight?.let { dropVsMedianPct(it, similar) } }

fun Stay.belowUsualPct(): Double? = usualPerNight?.let { usual -> perNight?.let { dropVsMedianPct(it, usual) } }

private const val MANY_REVIEWS = 10

fun List<Stay>.sortedFor(sort: StaySort): List<Stay> = when (sort) {
    // Cheap for a place that people like; the rest follows by price.
    StaySort.DEAL -> sortedWith(
        compareByDescending<Stay> { if ((it.rating ?: 0.0) >= 4) maxOf(it.belowSimilarPct() ?: 0.0, 0.0) else 0.0 }
            .thenBy { it.perNight },
    )

    StaySort.PRICE -> sortedBy { it.perNight }

    // One happy guest is not a rating yet.
    StaySort.RATING -> sortedWith(
        compareByDescending<Stay> { it.reviews >= MANY_REVIEWS }.thenByDescending { it.rating ?: 0.0 }
            .thenByDescending { it.reviews },
    )
}

private const val CLEAR_DROP = 0.95
private const val FIRST_NEWS = 0.9

/**
 * Whether the price now is news for the one who watches. [told] is the price of the last notification, [earlier] are
 * prices of the days before. The same price is never announced twice.
 */
fun StayWatch.isNews(now: Stay, told: Double?, earlier: List<Double>): Boolean {
    val price = now.perNight ?: return false
    val limit = maxPerNight
    return when {
        limit != null && price > limit -> false
        told != null -> price <= told * CLEAR_DROP
        limit != null -> true
        now.reason == StayReason.BELOW_USUAL || now.reason == StayReason.LOWEST_YET -> true
        else -> earlier.lastOrNull()?.let { price <= it * FIRST_NEWS } ?: false
    }
}
