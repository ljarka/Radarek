package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.Ticket
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OffersTest {
    private val today = LocalDate.parse("2026-12-25")

    /** Thursday to Sunday. */
    private val offer = FlightOffer(
        sourceId = "ryanair",
        airline = "FR",
        origin = "WMI",
        destination = "BCN",
        departDate = LocalDate.parse("2027-01-14"),
        returnDate = LocalDate.parse("2027-01-17"),
        price = 250.0,
        bookingUrl = "https://example.com",
        fetchedAt = Instant.EPOCH,
    )
    private val query = SearchQuery(origins = listOf("WMI"), destinations = listOf("BCN"))

    private fun SearchQuery.accepts(offer: FlightOffer) = matches(offer, today)

    @Test
    fun filtersByRouteDatesAndLength() {
        assertTrue(query.accepts(offer))
        assertTrue(query.copy(destinations = emptyList()).accepts(offer))
        assertFalse(query.copy(origins = listOf("WAW")).accepts(offer))
        assertFalse(query.copy(minTripDays = 4).accepts(offer))
        assertFalse(query.accepts(offer.copy(departDate = today, returnDate = today.plusDays(3))))
        assertTrue(
            query.copy(exactDepart = offer.departDate, exactReturn = offer.returnDate, minTripDays = 9).accepts(offer),
        )
    }

    @Test
    fun filtersByWeekdaysStopsPriceAndAirline() {
        assertTrue(query.copy(departWeekdays = setOf(DayOfWeek.THURSDAY)).accepts(offer))
        assertFalse(query.copy(departWeekdays = setOf(DayOfWeek.FRIDAY)).accepts(offer))
        assertFalse(query.copy(returnWeekdays = setOf(DayOfWeek.MONDAY)).accepts(offer))
        assertFalse(query.accepts(offer.copy(stops = 1)))
        assertTrue(query.copy(directOnly = false).accepts(offer.copy(stops = 1)))
        assertFalse(query.copy(maxPricePln = 249.0).accepts(offer))
        assertFalse(query.copy(airlines = setOf("W6")).accepts(offer))
    }

    @Test
    fun joinedTicketsAreFoundOnlyWhenAskedFor() {
        fun ticket(airline: String, from: String, to: String, at: String) = Ticket(
            "ryanair",
            airline,
            from,
            to,
            LocalDateTime.parse(at),
            price = 50.0,
            bookingUrl = "https://example.com",
        )
        val joined = offer.copy(
            stops = 1,
            tickets = listOf(
                ticket("FR", "WMI", "BGY", "2027-01-14T06:00"),
                ticket("W6", "BGY", "BCN", "2027-01-14T12:00"),
                ticket("LO", "BCN", "WMI", "2027-01-17T12:00"),
            ),
        )
        val joining = query.copy(separateTickets = true, directOnly = false)
        assertTrue(joining.accepts(joined))
        assertFalse(joining.copy(separateTickets = false).accepts(joined))
        assertFalse(joining.copy(directOnly = true).accepts(joined))
        assertFalse(joining.copy(airlines = setOf("FR", "W6")).accepts(joined))
        assertTrue(joining.copy(airlines = setOf("FR", "W6", "LO")).accepts(joined))
        assertEquals(listOf(2, 1), listOf(joined.ticketsThere.size, joined.ticketsBack.size))
        assertNotEquals(offer.offerKey, joined.offerKey)

        val fees = mapOf("FR" to 200.0, "W6" to 220.0)
        assertNull(BaggageFees(fees).estimate(joined))
        assertEquals(230.0, BaggageFees(fees + ("LO" to 40.0)).estimate(joined))
    }

    private fun rated(price: Double, baggage: Double, median: Double?): RatedOffer {
        val history = median?.let { usual -> List(12) { usual } }.orEmpty()
        return RatedOffer(
            offer.copy(price = price),
            baggage,
            DealRating.of(price, history, neededSamples = 10, daysSeen = 10),
        )
    }

    @Test
    fun sortsByEachCriterion() {
        val cheapBase = rated(100.0, baggage = 200.0, median = null)
        val cheapTotal = rated(150.0, baggage = 0.0, median = 160.0)
        val bigDrop = rated(400.0, baggage = 0.0, median = 800.0)
        val all = listOf(bigDrop, cheapTotal, cheapBase)
        assertEquals(cheapBase, all.sortedFor(OfferSort.BASE_PRICE).first())
        assertEquals(cheapTotal, all.sortedFor(OfferSort.TOTAL_PRICE).first())
        assertEquals(listOf(bigDrop, cheapTotal, cheapBase), all.sortedFor(OfferSort.BIGGEST_DROP))
    }

    @Test
    fun testDataNeverSharesAKeyWithARealOffer() {
        assertEquals("FR_WMI_BCN_2027-01-14_2027-01-17", offer.offerKey)
        assertEquals("TEST_FR_WMI_BCN_2027-01-14_2027-01-17", offer.copy(sourceId = "fake").offerKey)
    }
}
