package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.Deal
import com.github.ljarka.radarek.core.model.DealReason
import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.sources.ServerChanges
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Notifications about deals of the server that no rule asked for. */
@RunWith(RobolectricTestRunner::class)
class ExceptionalDealsTest {
    private val app = Fixture()

    @Before
    fun useServer() = runBlocking {
        app.settings.update {
            it.copy(serverUrl = "http://server", serverToken = "key", dataMode = DataMode.SELF_HOSTED)
        }
    }

    @After
    fun tearDown() = app.database.close()

    private fun deal(price: Double, destination: String = "BCN", reason: DealReason = DealReason.BELOW_USUAL) =
        Deal(app.offer(price, destination), reason, usualPrice = 300.0, daysSeen = 9)

    private suspend fun scanAfter(hours: Long, vararg deals: Deal) {
        app.clock.now += Duration.ofHours(hours)
        app.server.report = DealsReport(deals = deals.toList())
        app.scan.scan()
    }

    private fun titles() = app.sent.map { it.title.removePrefix("Wyjątkowa okazja: POZ → ") }

    @Test
    fun onlyTheBestDealOfADayIsAnnounced() = runBlocking {
        scanAfter(0, deal(200.0), deal(150.0, "MLA"))
        scanAfter(23, deal(100.0, "ATH"))
        assertEquals(listOf("MLA za 150 zł"), titles())
        val alert = app.sent.single()
        assertEquals(AlertType.EXCEPTIONAL, alert.type)
        assertTrue(alert.message, alert.message.endsWith("50% taniej niż zwykle (300 zł, historia z 9 dni)"))
        assertNotNull("The notification opens the details", app.prices.latest(alert.subjectKey))

        scanAfter(2, deal(100.0, "ATH"))
        assertEquals(listOf("MLA za 150 zł", "ATH za 100 zł"), titles())
    }

    @Test
    fun sameDestinationWaitsAWeekUnlessClearlyCheaper() = runBlocking {
        scanAfter(0, deal(200.0))
        scanAfter(48, deal(195.0))
        assertEquals(1, app.sent.size)
        scanAfter(1, deal(170.0))
        assertEquals(listOf("BCN za 200 zł", "BCN za 170 zł"), titles())
        scanAfter(24 * 7, deal(170.0))
        assertEquals(3, app.sent.size)
    }

    @Test
    fun shortHistoryIsNotExceptional() = runBlocking {
        val new = deal(20.0, "MLA", DealReason.AMONG_CHEAPEST).copy(usualPrice = null, daysSeen = 2)
        scanAfter(0, new, deal(250.0, reason = DealReason.LOWEST_YET))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun ruleSpeaksFirstAndTheSwitchTurnsItOff() = runBlocking {
        app.watches.save(WatchRule(name = "Dokądkolwiek", origins = listOf("POZ"), maxPricePln = 250.0))
        app.server.pages += ServerChanges(listOf(app.offer(200.0)), emptyList(), "1")
        scanAfter(0, deal(200.0))
        assertEquals(listOf(AlertType.DEAL), app.sent.map { it.type })

        app.settings.update { it.copy(exceptionalDeals = false) }
        scanAfter(1, deal(100.0, "MLA"))
        assertEquals(1, app.sent.size)
    }

    @Test
    fun oldServerWithoutDealsIsNotAFailure() = runBlocking {
        repeat(4) { app.scan.scan() }
        assertTrue(app.sent.isEmpty())
    }
}
