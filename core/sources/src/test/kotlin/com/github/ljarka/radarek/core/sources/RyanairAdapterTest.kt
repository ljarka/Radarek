package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.HourRange
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class RyanairAdapterTest {
    private val server = MockWebServer()
    private val clock = Clock.fixed(Instant.parse("2026-12-31T12:00:00Z"), ZoneOffset.UTC)
    private val oneMonth = SearchQuery(origins = listOf("WMI"), monthsAhead = 1, minTripDays = 3, maxTripDays = 3)
    private var eurRate: Double? = 4.0
    private lateinit var adapter: RyanairAdapter

    @Before
    fun setUp() {
        server.start()
        adapter =
            RyanairAdapter(PoliteHttpClient(OkHttpClient(), pauseMillis = 0L..0L), clock, { eurRate }, server.url("/"))
    }

    @After
    fun tearDown() = server.shutdown()

    private fun fixture(name: String) =
        checkNotNull(javaClass.getResource("/ryanair/$name")) { "No fixture $name" }.readText()

    private fun answer(body: String) = server.enqueue(MockResponse().setBody(body))

    private fun search(query: SearchQuery = oneMonth) = runBlocking { adapter.search(query) }

    @Test
    fun readsFares() {
        answer(fixture("round_trip_fares.json"))
        val result = search()
        assertEquals(RunStatus.OK, result.run.status)
        assertEquals(listOf("BCN", "MLA", "BGY"), result.offers.map { it.destination })
        val barcelona = result.offers.first()
        assertEquals(263.5, barcelona.price, 1e-9)
        assertEquals("PLN", barcelona.currency)
        assertEquals(LocalDate.parse("2027-01-14"), barcelona.departDate)
        assertEquals(LocalDate.parse("2027-01-17"), barcelona.returnDate)
        assertEquals(LocalTime.parse("06:35"), barcelona.departTime)
        assertEquals(3, barcelona.tripDays)
        assertTrue("originIata=WMI&destinationIata=BCN" in barcelona.bookingUrl)
    }

    @Test
    fun keepsOnlyWhatWasAskedFor() {
        answer(fixture("round_trip_fares.json"))
        assertEquals(
            listOf("BCN"),
            search(oneMonth.copy(departWeekdays = setOf(DayOfWeek.THURSDAY))).offers.map {
                it.destination
            },
        )
    }

    @Test
    fun noFaresIsEmptyAndNotAnError() {
        answer(fixture("empty.json"))
        assertEquals(RunStatus.EMPTY, search().run.status)
    }

    @Test
    fun unknownShapeIsAParseError() {
        answer(fixture("changed_shape.json"))
        assertEquals(RunStatus.PARSE_ERROR, search().run.status)
        answer("<html>Access denied</html>")
        assertEquals(RunStatus.PARSE_ERROR, search().run.status)
    }

    @Test
    fun pricesInAnotherCurrencyAreConverted() {
        answer(fixture("round_trip_fares.json").replace("\"PLN\"", "\"EUR\""))
        val offer = search().offers.first()
        assertEquals(1054.0, offer.price, 1e-9)
        assertEquals("PLN", offer.currency)
        assertEquals(263.5, offer.originalPrice ?: 0.0, 1e-9)
        assertEquals("EUR", offer.originalCurrency)
    }

    @Test
    fun pricesWithoutAnExchangeRateAreRefused() {
        eurRate = null
        answer(fixture("round_trip_fares.json").replace("\"PLN\"", "\"EUR\""))
        val result = search()
        assertEquals(RunStatus.PARSE_ERROR, result.run.status)
        assertTrue(result.offers.isEmpty())
    }

    @Test
    fun refusalStopsTheScanAtOnce() {
        server.enqueue(MockResponse().setResponseCode(403))
        val run = search(oneMonth.copy(monthsAhead = 4)).run
        assertEquals(RunStatus.BLOCKED_403, run.status)
        assertEquals(403, run.httpCode)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun longRateLimitIsNotRetried() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "600"))
        assertEquals(RunStatus.RATE_LIMITED_429, search().run.status)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun shortRateLimitIsRetriedOnce() {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "0"))
        answer(fixture("round_trip_fares.json"))
        assertEquals(RunStatus.OK, search().run.status)
    }

    @Test
    fun asksPerMonthAndNamesOnlyAFewDestinations() {
        val today = LocalDate.now(clock)
        val named = adapter.requestUrls(
            oneMonth.copy(origins = listOf("WMI", "WAW"), destinations = listOf("BCN", "AGP"), monthsAhead = 2),
            today,
        )
        assertEquals(2 * 2 * 2, named.size)
        assertEquals("2027-01-01", named.first().queryParameter("outboundDepartureDateFrom"))
        assertEquals("2027-01-31", named.first().queryParameter("outboundDepartureDateTo"))
        assertEquals("2027-02-28", named[1].queryParameter("outboundDepartureDateTo"))

        val many = adapter.requestUrls(oneMonth.copy(destinations = listOf("BCN", "AGP", "MLA", "BGY")), today)
        assertEquals(1, many.size)
        assertNull(many.single().queryParameter("arrivalAirportIataCode"))
        assertTrue(adapter.requestUrls(oneMonth.copy(airlines = setOf("W6")), today).isEmpty())
    }

    @Test
    fun findsAnotherWayBackForTheCheapestTrips() {
        answer(fixture("round_trip_fares.json"))
        repeat(6) { answer(fixture(if (it == 0) "one_way_fares.json" else "empty.json")) }
        val query = oneMonth.copy(destinations = listOf("BCN"), openJaw = true)
        val result = search(query)
        val trip = result.offers.single { it.isOpenJaw }
        assertEquals("GRO", trip.returnFrom)
        assertNull(trip.returnTo)
        assertEquals(119.0 + 80.0, trip.price, 1e-9)
        assertEquals(LocalTime.parse("21:10"), trip.returnTime)
        assertTrue("isReturn=false" in trip.bookingUrl && "originIata=GRO" in trip.returnBookingUrl.orEmpty())
        server.takeRequest()
        val asked = checkNotNull(server.takeRequest().requestUrl)
        assertEquals("/api/farfnd/v4/oneWayFares", asked.encodedPath)
        assertEquals("GRO", asked.queryParameter("departureAirportIataCode"))
        assertEquals("WMI", asked.queryParameter("arrivalAirportIataCode"))
        assertEquals("2027-01-17", asked.queryParameter("outboundDepartureDateFrom"))
    }

    @Test
    fun asksAndFiltersByHours() {
        val query = oneMonth.copy(departHours = HourRange(16, 24), returnHours = HourRange(8, 12))
        val url = adapter.requestUrls(query, LocalDate.now(clock)).single()
        assertEquals("16:00", url.queryParameter("outboundDepartureTimeFrom"))
        assertEquals("23:59", url.queryParameter("outboundDepartureTimeTo"))
        assertEquals("11:59", url.queryParameter("inboundDepartureTimeTo"))
        answer(fixture("round_trip_fares.json"))
        assertTrue(search(oneMonth.copy(departHours = HourRange(16, 24))).offers.none { it.destination == "BCN" })
    }
}
