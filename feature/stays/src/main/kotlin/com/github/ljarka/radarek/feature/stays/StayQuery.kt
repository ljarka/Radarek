package com.github.ljarka.radarek.feature.stays

import com.github.ljarka.radarek.core.domain.StayFilter
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.model.StayParty
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val MAX_AREAS = 5
internal const val MAX_NIGHTS = 14
internal const val MAX_ADULTS = 8
internal const val MAX_CHILDREN = 4
internal const val DEFAULT_RATING = 4.5

/** What the user looks for. The server is asked only about [areas] and [party]; the rest hides places on the phone. */
@Serializable
data class StayQuery(
    val areas: List<String>,
    val party: StayParty,
    val maxPerNight: Int? = null,
    val minRating: Double = DEFAULT_RATING,
    val breakfast: Boolean = false,
    val freeCancellation: Boolean = false,
    val amenities: Set<StayAmenity> = emptySet(),
) {
    val filter: StayFilter
        get() = StayFilter(maxPerNight?.toDouble(), minRating, breakfast, freeCancellation, amenities)

    fun withoutFilters() = StayQuery(areas, party, minRating = 0.0)

    fun toText(): String = json.encodeToString(this)

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun of(text: String): StayQuery = json.decodeFromString(text)

        fun first(today: LocalDate) = StayQuery(listOf("tatry"), StayParty(weekends(today).first()))
    }
}

/** The coming Fridays. */
internal fun weekends(today: LocalDate, count: Int = 8): List<LocalDate> {
    val first = today.with(TemporalAdjusters.next(DayOfWeek.FRIDAY))
    return List(count) { first.plusWeeks(it.toLong()) }
}
