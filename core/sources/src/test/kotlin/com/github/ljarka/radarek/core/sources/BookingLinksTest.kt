package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.TripRequest
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookingLinksTest {
    private val trip =
        TripRequest("WAW", "BCN", LocalDate.parse("2027-01-14"), LocalDate.parse("2027-01-17"), passengers = 2)

    @Test
    fun linksCarryRouteAndDates() {
        assertEquals(
            "https://wizzair.com/pl-pl/booking/select-flight/WAW/BCN/2027-01-14/2027-01-17/2/0/0/null",
            BookingLinks.wizzAir(trip),
        )
        val google = BookingLinks.googleFlights(trip)
        assertTrue(google, "Flights%20from%20WAW%20to%20BCN%20on%202027-01-14%20through%202027-01-17" in google)
        val ryanair = BookingLinks.ryanair(trip)
        assertTrue(ryanair, "adults=2" in ryanair && "dateOut=2027-01-14&dateIn=2027-01-17" in ryanair)
    }
}
