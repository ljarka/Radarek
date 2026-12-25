package com.github.ljarka.radarek.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** "WAW/WMI to BCN/AGP, 3-4 days, Thu/Fri, up to 380 zl, 25% below the median": checked in the background. */
@Serializable
data class WatchRule(
    val id: Long = 0,
    val name: String,
    val origins: List<String>,
    val destinations: List<String> = emptyList(),
    val tripDays: List<Int> = listOf(2, 3, 4, 5),
    val departWeekdays: Set<DayOfWeek> = emptySet(),
    val returnWeekdays: Set<DayOfWeek> = emptySet(),
    val monthsAhead: Int = 3,
    /** Set when the user wants only these dates; then the months, the stay and the weekdays do not matter. */
    @Serializable(LocalDateSerializer::class) val exactDepart: LocalDate? = null,
    @Serializable(LocalDateSerializer::class) val exactReturn: LocalDate? = null,
    val departHours: HourRange = HourRange(),
    val returnHours: HourRange = HourRange(),
    val openJaw: Boolean = false,
    val separateTickets: Boolean = false,
    val directOnly: Boolean = true,
    val airlines: Set<String> = emptySet(),
    val maxPricePln: Double,
    val includeBaggageInAlert: Boolean = false,
    val minDropVsMedianPct: Int = 25,
    val cooldownHours: Int = 48,
    val enabled: Boolean = true,
    @Serializable(InstantSerializer::class) val lastCheckedAt: Instant? = null,
    val lastStatus: RunStatus? = null,
) {
    /** Its dates have passed, so there is nothing left to check. */
    fun isOver(today: LocalDate): Boolean = exactDepart != null && exactDepart <= today

    /** The search behind the rule. No price limit: dearer fares are needed for the median. */
    fun toQuery(): SearchQuery = SearchQuery(
        origins = origins,
        destinations = destinations,
        monthsAhead = monthsAhead,
        exactDepart = exactDepart,
        exactReturn = exactReturn,
        minTripDays = tripDays.minOrNull() ?: 1,
        maxTripDays = tripDays.maxOrNull() ?: 7,
        departWeekdays = departWeekdays,
        returnWeekdays = returnWeekdays,
        departHours = departHours,
        returnHours = returnHours,
        openJaw = openJaw,
        separateTickets = separateTickets,
        directOnly = directOnly,
        airlines = airlines,
    )
}
