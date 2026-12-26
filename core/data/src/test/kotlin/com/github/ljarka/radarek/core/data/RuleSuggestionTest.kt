package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.WatchRule
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The limit suggested for a rule comes from prices of its own places and dates. */
@RunWith(RobolectricTestRunner::class)
class RuleSuggestionTest {
    private val app = Fixture()
    private val rule =
        WatchRule(name = "Malta", origins = listOf("POZ"), destinations = listOf("MLA"), maxPricePln = 0.0)

    @After
    fun tearDown() = app.database.close()

    private suspend fun suggestion(rule: WatchRule = this.rule) = app.prices.observeSuggestion(rule).first()

    @Test
    fun pricesOfOtherPlacesAreNotUsed() = runBlocking {
        app.prices.record(listOf(app.offer(100.0, "BCN")))
        assertNull(suggestion())
        app.prices.record(listOf(app.offer(1000.0, "MLA")))
        val found = checkNotNull(suggestion())
        assertEquals(900.0, found.price?.limit)
        assertEquals("MLA", found.cheapest?.destination)
        assertEquals(90.0, checkNotNull(suggestion(rule.copy(destinations = emptyList()))).price?.limit)
    }

    @Test
    fun baggageOfAnUnknownAirlineGivesNoLimit() = runBlocking {
        app.prices.record(listOf(app.offer(1000.0, "MLA").copy(airline = "LH")))
        val found = checkNotNull(suggestion(rule.copy(includeBaggageInAlert = true)))
        assertNull(found.price)
        assertEquals("LH", found.cheapest?.airline)
    }

    @Test
    fun afterAWeekTheHistoryDecides() = runBlocking {
        listOf(1000.0, 700.0, 1000.0, 1100.0, 750.0, 1000.0, 1000.0, 1000.0).forEach { price ->
            app.prices.record(listOf(app.offer(price, "MLA")))
            app.clock.now += Duration.ofDays(1)
        }
        val found = checkNotNull(suggestion()?.price)
        assertEquals(750.0, found.limit, 0.0)
        assertEquals(1000.0, found.usual)
        assertEquals(2, found.daysWithinLimit)
    }

    @Test
    fun preparedRuleIsTakenOnce() {
        app.watches.prepare(rule)
        assertEquals(rule, app.watches.takePrepared())
        assertNull(app.watches.takePrepared())
    }
}
