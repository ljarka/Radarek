package com.github.ljarka.radarek.core.model

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

/** The server takes no more, and each one means more questions to the airline. */
const val MAX_ORIGINS = 30
private const val WEEK = 7

data class DateRange(val from: LocalDate, val to: LocalDate)

/** What the user is looking for. No destinations means "anywhere"; empty day or airline sets mean "any". */
@Serializable
data class SearchQuery(
    val origins: List<String> = listOf("POZ", "WAW", "WMI", "BER"),
    val destinations: List<String> = emptyList(),
    val monthsAhead: Int = 3,
    @Serializable(LocalDateSerializer::class) val exactDepart: LocalDate? = null,
    @Serializable(LocalDateSerializer::class) val exactReturn: LocalDate? = null,
    val minTripDays: Int = 2,
    val maxTripDays: Int = 5,
    val departWeekdays: Set<DayOfWeek> = emptySet(),
    val returnWeekdays: Set<DayOfWeek> = emptySet(),
    /** Hours of departure there and back. */
    val departHours: HourRange = HourRange(),
    val returnHours: HourRange = HourRange(),
    /** Also trips that come back from a neighbouring airport or to another of [origins]. */
    val openJaw: Boolean = false,
    /** Also trips joined from separate tickets: other airlines there and back, and changes unless [directOnly]. */
    val separateTickets: Boolean = false,
    val directOnly: Boolean = true,
    val maxPricePln: Double? = null,
    val passengers: Int = 1,
    val airlines: Set<String> = emptySet(),
) {
    val anywhere: Boolean get() = destinations.isEmpty()

    /** Shortest and longest stay; exact dates decide it when both are set. */
    val tripLength: IntRange
        get() = if (exactDepart != null && exactReturn != null) {
            ChronoUnit.DAYS.between(exactDepart, exactReturn).toInt().let { it..it }
        } else {
            minTripDays..maxTripDays
        }

    /** Months the trip can fall in, without those the dates only touch. */
    fun months(today: LocalDate): List<Int> {
        val departs = departRange(today)
        val end = exactReturn ?: departs.to.plusDays(tripLength.first.toLong())
        val days = generateSequence(departs.from) { it.plusDays(1) }.takeWhile { it <= end }
            .groupingBy { it.monthValue }.eachCount()
        val most = days.values.maxOrNull() ?: return emptyList()
        return days.filterValues { it >= minOf(most, WEEK) }.keys.toList()
    }

    /** Departure dates to search; from tomorrow, because today's fares are never a plan. */
    fun departRange(today: LocalDate): DateRange = exactDepart?.let { DateRange(it, it) }
        ?: DateRange(today.plusDays(1), today.plusMonths(monthsAhead.toLong()))
}

@Serializable
data class SearchPreset(val name: String, val query: SearchQuery)

@Serializable
data class AirportGroup(val name: String, val airports: List<String>)
