package com.github.ljarka.radarek.core.data

import android.content.Intent
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.model.StaySourceState
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import com.github.ljarka.radarek.core.model.WatchedStay
import com.github.ljarka.radarek.core.model.WatchedStays
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.StayClient
import java.time.Duration
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StaysTest {
    private val fixture = Fixture()
    private val source = StaySourceState("history", "Noclegownik")
    private val party = StayParty(LocalDate.parse("2027-01-15"))
    private val stay = Stay(
        "a", "Willa", place = "Zakopane", lat = 49.3, lon = 19.9, checkIn = party.checkIn, nights = 2,
        total = 400.0, perNight = 200.0,
    )
    private val watch =
        StayWatch(StayWatch.placeId("a", party), StayWatchKind.PLACE, "Willa", placeId = "a", checkIn = party.checkIn)

    @After
    fun tearDown() = fixture.database.close()

    private suspend fun connect() =
        fixture.settings.update { it.copy(dataMode = DataMode.SELF_HOSTED, serverUrl = "http://server") }

    private fun serverKnows(price: Double, before: Double? = null) {
        val history = listOfNotNull(before?.let { DayPrice(LocalDate.parse("2026-12-24"), it) })
        val now = stay.copy(perNight = price, total = price * 2)
        fixture.staySource.known = WatchedStays(source, listOf(WatchedStay(watch.id, stay = now, history = history)))
    }

    @Test
    fun `says why there are no stays`() = runTest {
        assertEquals(StayReply.NoServer, fixture.stays.deals())
        connect()
        fixture.staySource.refusal = RemoteScraperClient.NOT_FOUND
        assertEquals(StayReply.OldServer, fixture.stays.deals())
        fixture.staySource.refusal = StayClient.NOT_UNDERSTOOD
        assertEquals("a region it does not know", StayReply.OldServer, fixture.stays.search(listOf("mazowsze"), party))
        fixture.staySource.refusal = StayClient.OFF
        assertEquals(StayReply.Off, fixture.stays.search(listOf("tatry"), party))
        fixture.staySource.refusal = null
        assertEquals(StayReply.TooLong, fixture.stays.search(listOf("tatry"), party))
    }

    @Test
    fun `earlier deals stay when the server cannot be reached, without weekends that have begun`() = runTest {
        connect()
        val begun = stay.copy(id = "b", checkIn = LocalDate.parse("2026-12-25"))
        fixture.staySource.found = StayDeals(source, fixture.clock.instant(), deals = listOf(stay, begun))
        fixture.stays.deals()
        fixture.staySource.down = true
        fixture.connectivity.online.value = false
        val answer = fixture.stays.deals() as StayReply.Failed
        assertEquals(ConnectionProblem.NO_INTERNET, answer.broken.problem)
        assertEquals(listOf(stay), answer.last?.deals)
    }

    @Test
    fun `a place found before is known for the same dates only`() = runTest {
        connect()
        fixture.staySource.results = StayResults(source, listOf(stay))
        fixture.stays.search(listOf("tatry"), party)
        assertEquals(stay, fixture.stays.seen("a", party))
        assertNull(fixture.stays.seen("a", party.copy(nights = 3)))
        assertNull(fixture.stays.seen("a", party.copy(checkIn = party.checkIn.plusDays(7))))
    }

    @Test
    fun `a drop is announced once and counted as unread`() = runTest {
        connect()
        fixture.stayWatches.save(watch)
        serverKnows(200.0, before = 260.0)
        assertTrue(fixture.stayChecker.check())
        assertEquals(listOf(watch.id), fixture.staySource.watches.map { it.id })
        assertEquals(listOf("a"), fixture.staysSent.map { it.stay.id })
        fixture.stayChecker.check()
        assertEquals("the same price again", 1, fixture.staysSent.size)
        serverKnows(150.0)
        fixture.stayChecker.check()
        val state = fixture.stayWatches.state.first()
        assertEquals(listOf(150.0, 200.0), state.alerts.map { it.stay.perNight })
        assertEquals(2, state.unread)
        fixture.stayWatches.setRead()
        assertEquals(0, fixture.stayWatches.state.first().unread)
    }

    @Test
    fun `a blocked key is remembered with what was known`() = runTest {
        connect()
        fixture.stayWatches.save(watch)
        serverKnows(200.0)
        fixture.staySource.known = fixture.staySource.known!!.copy(source = source.copy(status = RunStatus.BLOCKED_403))
        fixture.stayChecker.check()
        val state = fixture.stayWatches.state.first()
        assertEquals(RunStatus.BLOCKED_403, state.source?.status)
        assertEquals(200.0, state.known.getValue(watch.id).stay?.perNight)
    }

    @Test
    fun `watches that are off or over are not sent, and removing one forgets it`() = runTest {
        connect()
        fixture.stayWatches.save(watch)
        serverKnows(200.0)
        fixture.stayChecker.check()
        fixture.stayWatches.save(watch.copy(enabled = false))
        assertTrue(fixture.stayChecker.check())
        assertTrue(fixture.staySource.watches.isEmpty())
        fixture.stayWatches.save(watch)
        fixture.clock.now += Duration.ofDays(60)
        fixture.stayChecker.check()
        assertTrue(fixture.staySource.watches.isEmpty())
        fixture.stayWatches.remove(watch.id)
        assertEquals(StayWatchState(), fixture.stayWatches.state.first().copy(source = null))
    }

    @Test
    fun `without an answer nothing changes`() = runTest {
        connect()
        fixture.stayWatches.save(watch)
        fixture.staySource.down = true
        assertFalse(fixture.stayChecker.check())
        assertEquals(listOf(watch), fixture.stayWatches.state.first().watches)
    }

    @Test
    fun `a notification leads to the same place and dates`() {
        val link = StayLink("a", party.copy(adults = 3, children = listOf(4, 9)))
        assertEquals(link, StayLink.from(link.into(Intent())))
        assertNull(StayLink.from(Intent()))
    }
}
