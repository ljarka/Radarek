package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.Deal
import com.github.ljarka.radarek.core.model.DealReason
import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.RoutePrices
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DealsRepositoryTest {
    private val fixture = Fixture()

    @After
    fun tearDown() = fixture.database.close()

    private suspend fun connect() =
        fixture.settings.update { it.copy(dataMode = DataMode.SELF_HOSTED, serverUrl = "http://server") }

    @Test
    fun `says why there are no deals`() = runTest {
        assertEquals(DealsAnswer.NoServer, fixture.deals.deals())
        connect()
        assertEquals(DealsAnswer.OldServer, fixture.deals.deals())
        fixture.server.report = DealsReport(destinations = 84)
        assertEquals(DealsAnswer.Found(DealsReport(destinations = 84)), fixture.deals.deals())
        fixture.server.down = true
        assertTrue(fixture.deals.deals() is DealsAnswer.Failed)
    }

    @Test
    fun `earlier deals stay when the server cannot be reached`() = runTest {
        connect()
        val deal = Deal(fixture.offer(99.0), DealReason.LOWEST_YET, 200.0, 21)
        val departed = deal.copy(offer = deal.offer.copy(departDate = LocalDate.parse("2026-12-25")))
        fixture.server.report = DealsReport(fixture.clock.instant(), listOf("POZ"), 1, listOf(deal, departed))
        fixture.deals.deals()
        fixture.server.down = true
        fixture.connectivity.online.value = false
        val answer = fixture.deals.deals() as DealsAnswer.Failed
        assertEquals(ConnectionProblem.NO_INTERNET, answer.broken.problem)
        assertEquals(listOf(deal), answer.last?.deals)
        fixture.settings.update { it.copy(serverUrl = "http://another") }
        assertNull((fixture.deals.deals() as DealsAnswer.Failed).last)
    }

    @Test
    fun `without a server a route has the lowest price of each day read on the phone`() = runTest {
        repeat(8) { day ->
            fixture.prices.record(listOf(fixture.offer(200.0 + day), fixture.offer(300.0)))
            fixture.clock.now += Duration.ofDays(1)
        }
        fixture.clock.now -= Duration.ofDays(1)
        val route = fixture.deals.route("POZ", "BCN").prices
        assertEquals((0..7).map { 200.0 + it }, route.days.map { it.price })
        assertEquals("the median of the days before today", 203.0, route.usualPrice!!, 0.0)
        assertEquals(1, route.trips.size)
    }

    @Test
    fun `the history of the server wins and its trips join those read on the phone`() = runTest {
        connect()
        fixture.prices.record(listOf(fixture.offer(200.0)))
        val cheaper = fixture.offer(150.0).copy(departDate = LocalDate.parse("2027-01-13"))
        fixture.server.route =
            RoutePrices(listOf(DayPrice(LocalDate.parse("2026-12-25"), 150.0)), trips = listOf(cheaper))
        val route = fixture.deals.route("POZ", "BCN").prices
        assertEquals(listOf(150.0), route.days.map { it.price })
        assertEquals(listOf(150.0, 200.0), route.trips.map { it.price })
        fixture.server.down = true
        val own = fixture.deals.route("POZ", "BCN")
        assertEquals(listOf(200.0), own.prices.days.map { it.price })
        assertEquals("the phone says that it is only its own", ConnectionProblem.SERVER_SILENT, own.broken?.problem)
    }
}
