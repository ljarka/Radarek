package com.github.ljarka.radarek.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable

/** Ids of the sources that are not airline adapters. */
object SourceIds {
    /** Generated test data. Never shown or counted together with real prices. */
    const val FAKE = "fake"

    /** A price the user typed in after checking the airline's page. */
    const val MANUAL = "manual"
}

/** One price seen for one flight on given dates. Every source returns this shape. Prices are per person. */
@Serializable
data class FlightOffer(
    val sourceId: String,
    val airline: String,
    val origin: String,
    val destination: String,
    @Serializable(LocalDateSerializer::class) val departDate: LocalDate,
    @Serializable(LocalDateSerializer::class) val returnDate: LocalDate? = null,
    @Serializable(LocalTimeSerializer::class) val departTime: LocalTime? = null,
    @Serializable(LocalTimeSerializer::class) val returnTime: LocalTime? = null,
    val stops: Int = 0,
    val price: Double,
    val currency: String = PLN,
    val bookingUrl: String,
    @Serializable(InstantSerializer::class) val fetchedAt: Instant,
    /** What the airline asked for, when [price] was converted from another currency. */
    val originalPrice: Double? = null,
    val originalCurrency: String? = null,
) {
    val isDirect: Boolean get() = stops == 0
    val isTestData: Boolean get() = sourceId == SourceIds.FAKE

    /** Nights away; 0 for a one-way flight. */
    val tripDays: Int get() = returnDate?.let { ChronoUnit.DAYS.between(departDate, it).toInt() } ?: 0

    /** The same flight on the same dates, whichever source reported it. Test data has its own keys. */
    val offerKey: String
        get() = listOfNotNull(
            "TEST".takeIf { isTestData },
            airline,
            origin,
            destination,
            departDate.toString(),
            returnDate?.toString() ?: "OW",
        ).joinToString("_")

    companion object {
        const val PLN = "PLN"
    }
}
