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

    /** What other people's searches on Aviasales have seen in the last days, not a live price. */
    const val AVIASALES = "aviasales"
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
    /** Set when the way back starts elsewhere than [destination] or ends elsewhere than [origin]. */
    val returnFrom: String? = null,
    val returnTo: String? = null,
    /** The way back is a ticket of its own; then [bookingUrl] is only the way there. */
    val returnBookingUrl: String? = null,
    /** The day a price that is not live was seen; the oldest one when there are several [tickets]. */
    @Serializable(LocalDateSerializer::class) val foundOn: LocalDate? = null,
    /** Every flight of a trip joined from separate tickets, in order; empty for a trip on one ticket. */
    val tickets: List<Ticket> = emptyList(),
) {
    val isDirect: Boolean get() = stops == 0
    val isOpenJaw: Boolean get() = returnFrom != null || returnTo != null
    val isSeparateTickets: Boolean get() = tickets.isNotEmpty()

    /** All sources of the price. */
    val sourceIds: List<String> get() = tickets.map { it.sourceId }.distinct().ifEmpty { listOf(sourceId) }
    val airlines: List<String> get() = tickets.map { it.airline }.distinct().ifEmpty { listOf(airline) }

    /** Not a live price, so it has to be checked before buying. */
    val isCached: Boolean get() = sourceId != SourceIds.MANUAL && SourceIds.AVIASALES in sourceIds

    /** The [tickets] of the way there and of the way back. */
    val ticketsThere: List<Ticket> get() = tickets.take(tickets.indexOfFirst { it.destination == destination } + 1)
    val ticketsBack: List<Ticket> get() = tickets.drop(ticketsThere.size)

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
            "${returnFrom ?: destination}-${returnTo ?: origin}".takeIf { isOpenJaw },
            tickets.joinToString("+") { "${it.airline}-${it.origin}-${it.destination}" }.takeIf { isSeparateTickets },
        ).joinToString("_")

    companion object {
        const val PLN = "PLN"
    }
}
