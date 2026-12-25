package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.domain.DealLevel
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.sources.ServerChanges
import java.time.Duration
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DataLayerTest {
    private val app = Fixture()
    private val anywhere = WatchRule(name = "Dokądkolwiek", origins = listOf("POZ"), maxPricePln = 250.0)

    @After
    fun tearDown() = app.database.close()

    private suspend fun useServer() = app.settings.update {
        it.copy(serverUrl = "http://server", serverToken = "key", dataMode = DataMode.SELF_HOSTED)
    }

    private suspend fun scanAfter(hours: Long) {
        app.clock.now += Duration.ofHours(hours)
        app.scan.scan()
    }

    @Test
    fun ruleForAnyDestinationAlertsOnceUntilThePriceDropsFurther() = runBlocking {
        app.watches.save(anywhere)
        app.airline.offers = listOf(app.offer(200.0), app.offer(400.0, "MLA"))
        app.scan.scan()
        assertEquals(listOf("POZ → BCN za 200 zł"), app.sent.map { it.title })

        scanAfter(hours = 6)
        app.airline.offers = listOf(app.offer(195.0))
        scanAfter(hours = 6)
        assertEquals(1, app.sent.size)

        app.airline.offers = listOf(app.offer(170.0))
        scanAfter(hours = 6)
        assertEquals("POZ → BCN za 170 zł", app.sent.last().title)

        app.alerts.setMuted(app.offer(0.0).offerKey, true)
        app.airline.offers = listOf(app.offer(50.0))
        scanAfter(hours = 100)
        assertEquals(2, app.sent.size)
    }

    @Test
    fun withEnoughHistoryOnlyADropBelowTheMedianCounts() = runBlocking {
        app.watches.save(anywhere)
        repeat(12) {
            app.clock.now += Duration.ofHours(12)
            app.prices.record(listOf(app.offer(240.0)))
        }
        app.airline.offers = listOf(app.offer(230.0))
        scanAfter(hours = 1)
        assertTrue(app.sent.isEmpty())
        app.airline.offers = listOf(app.offer(170.0))
        scanAfter(hours = 1)
        assertEquals(1, app.sent.size)
        assertEquals(DealLevel.GREAT, app.prices.rateOne(app.offer(170.0)).rating.level)
    }

    @Test
    fun brokenSourceWarnsOnceAfterThreeEmptyRuns() = runBlocking {
        app.watches.save(anywhere)
        app.airline.status = RunStatus.PARSE_ERROR
        repeat(5) { scanAfter(hours = 6) }
        assertEquals(listOf(AlertType.HEALTH), app.sent.map { it.type })
    }

    @Test
    fun refusingSourceIsLeftAlone() = runBlocking {
        app.airline.status = RunStatus.BLOCKED_403
        app.onDevice.search(SearchQuery())
        val second = app.onDevice.search(SearchQuery())
        assertEquals(1, app.airline.asked)
        assertEquals(RunStatus.BLOCKED_403, second.runs.single().status)
        app.clock.now += Duration.ofHours(2)
        app.onDevice.search(SearchQuery())
        assertEquals(2, app.airline.asked)
    }

    @Test
    fun monitoredFavouriteAlertsAtItsTarget() = runBlocking {
        app.saved.save(app.offer(300.0))
        val bookmark = app.saved.offers.first().single()
        app.saved.update(bookmark.copy(status = SavedStatus.MONITORED, alertTargetPricePln = 210.0))
        app.airline.offers = listOf(app.offer(220.0))
        app.scan.scan()
        assertTrue(app.sent.isEmpty())
        app.airline.offers = listOf(app.offer(205.0))
        scanAfter(hours = 6)
        assertEquals(1, app.sent.size)
    }

    @Test
    fun removedFavouriteCanBePutBackWithItsNote() = runBlocking {
        app.saved.save(app.offer(300.0))
        val bookmark = app.saved.offers.first().single().copy(note = "Urodziny")
        app.saved.update(bookmark)
        app.saved.remove(bookmark.offer.offerKey)
        app.saved.restore(bookmark)
        assertEquals(bookmark, app.saved.offers.first().single())
    }

    @Test
    fun serverPricesAreDownloadedPageByPageAndOnlyOnce() = runBlocking {
        useServer()
        app.watches.save(anywhere)
        val run = SourceRun("ryanair", RunStatus.OK, 1, ranAt = app.clock.instant())
        app.server.pages += ServerChanges(listOf(app.offer(200.0)), listOf(run), "x-1-1", hasMore = true)
        app.server.pages += ServerChanges(listOf(app.offer(240.0, "MLA")), emptyList(), "x-2-1")
        app.scan.scan()
        assertEquals(0, app.airline.asked)
        assertEquals(listOf(anywhere.toQuery()), app.server.queries)
        assertEquals(listOf(null, "x-1-1"), app.server.cursors)
        assertEquals("x-2-1", app.settings.current().serverCursor)
        assertEquals(listOf("BCN", "MLA"), app.sent.map { it.subjectKey.split("_")[2] })
        scanAfter(hours = 1)
        assertEquals(2, app.sent.size)
    }

    @Test
    fun silentServerIsReportedAndLosesNothing() = runBlocking {
        useServer()
        app.server.down = true
        repeat(3) { scanAfter(hours = 1) }
        assertEquals(listOf("Twój serwer nie zwraca cen"), app.sent.map { it.title })
        assertNull(app.settings.current().serverCursor)
    }

    @Test
    fun ideasWaitForTheServerAndComeBackAnswered() = runBlocking {
        app.ideas.add("  Mapa lotów ")
        assertFalse(app.ideas.sync())
        assertFalse(app.ideas.ideas.first().single().synced)
        useServer()
        app.server.down = true
        assertFalse(app.ideas.sync())
        app.server.down = false
        app.server.answerIdeas = { sent -> sent.map { it.copy(status = IdeaStatus.PLANNED, reply = "W 0.2") } }
        assertTrue(app.ideas.sync())
        val item = app.ideas.ideas.first().single()
        assertEquals(
            listOf("Mapa lotów", IdeaStatus.PLANNED, "W 0.2", true),
            item.run {
                listOf(idea.text, idea.status, idea.reply, synced)
            },
        )
        app.server.answerIdeas = { emptyList() }
        app.ideas.remove(item.idea)
        assertTrue(app.ideas.sync())
        assertTrue(app.ideas.ideas.first().isEmpty())
        assertTrue(app.database.ideas().all().isEmpty())
    }

    @Test
    fun testDataLeavesNoTraceAndNeverMixesWithPrices() = runBlocking {
        app.prices.record(listOf(app.offer(300.0)))
        app.settings.update { it.copy(testData = true) }
        val made = app.onDevice.search(SearchQuery(origins = listOf("POZ"))).offers
        assertTrue(made.isNotEmpty() && made.all { it.isTestData })
        assertEquals(0, app.airline.asked)
        assertEquals(1, app.prices.rateOne(app.offer(300.0)).rating.samples)
        app.cleaner.clean()
        assertNull(app.prices.latest(made.first().offerKey))
        assertEquals(300.0, app.prices.latest(app.offer(0.0).offerKey)?.price)
        assertTrue(app.runs.recent("fake").isEmpty())
    }

    @Test
    fun rulesSurviveExportAndImport() = runBlocking {
        app.watches.save(anywhere)
        val backup = WatchBackup(app.watches)
        val file = backup.export()
        assertEquals(0, backup.import(file))
        app.watches.remove(app.watches.all().single().id)
        assertEquals(1, backup.import(file))
        assertEquals(anywhere, app.watches.all().single().copy(id = 0))
        assertNull(backup.import("nie json"))
    }
}
