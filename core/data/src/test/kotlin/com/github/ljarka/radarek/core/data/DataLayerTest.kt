package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.domain.DealLevel
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.HourRange
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.Ticket
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.sources.ServerChanges
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
        app.watches.save(anywhere.copy(name = "Druga"))
        repeat(5) { scanAfter(hours = 6) }
        assertEquals(listOf(AlertType.HEALTH), app.sent.map { it.type })
        app.airline.status = RunStatus.OK
        scanAfter(hours = 6)
        app.airline.status = RunStatus.PARSE_ERROR
        repeat(3) { scanAfter(hours = 6) }
        assertEquals(2, app.sent.size)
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
        assertEquals(RunStatus.OK, app.watches.all().single().lastStatus)
        assertEquals(listOf(anywhere.toQuery()), app.server.queries)
        assertEquals(listOf(null, "x-1-1"), app.server.cursors)
        assertEquals("x-2-1", app.settings.current().serverCursor)
        assertEquals(listOf("BCN", "MLA"), app.sent.map { it.subjectKey.split("_")[2] })
        scanAfter(hours = 1)
        assertEquals(2, app.sent.size)
    }

    @Test
    fun sameReadingTwiceIsStoredOnce() = runBlocking {
        useServer()
        app.server.found = listOf(app.offer(200.0))
        val offer = app.selfHosted.search(SearchQuery(origins = listOf("POZ"))).offers.single()
        assertEquals(200.0, app.prices.latest(offer.offerKey)?.price)
        app.server.pages += ServerChanges(listOf(offer), emptyList(), "x-1-1")
        app.scan.scan()
        assertEquals(1, app.prices.observeOffer(offer.offerKey).first().size)
    }

    @Test
    fun checkNowMakesTheServerSearchAndOldPricesDoNotAlert() = runBlocking {
        useServer()
        app.watches.save(anywhere)
        val old = app.offer(90.0, "MLA").copy(fetchedAt = app.clock.instant() - Duration.ofDays(30))
        app.server.pages += ServerChanges(listOf(old), emptyList(), "x-1-1")
        app.server.found = listOf(app.offer(200.0))
        app.scan.scan(checkNow = true)
        assertEquals(listOf("POZ → BCN za 200 zł"), app.sent.map { it.title })
    }

    @Test
    fun ruleSaysThatTheServerStillSearchesUntilTheAnswerComes() = runBlocking {
        useServer()
        app.watches.save(anywhere)
        app.server.stillSearching = true
        assertTrue(app.scan.scan(checkNow = true))
        assertEquals(RunStatus.STILL_SEARCHING, app.watches.all().single().lastStatus)
        assertTrue("Nothing new yet", app.scan.scan())

        val run = SourceRun("aviasales", RunStatus.OK, 1, ranAt = app.clock.instant())
        app.server.pages += ServerChanges(listOf(app.offer(200.0)), listOf(run), "x-1-1")
        assertFalse(app.scan.scan())
        assertEquals(RunStatus.OK, app.watches.all().single().lastStatus)
        assertEquals(listOf("POZ → BCN za 200 zł"), app.sent.map { it.title })
    }

    @Test
    fun ruleShowsThatTheAirlineRefusesTheServer() = runBlocking {
        useServer()
        app.watches.save(anywhere)
        val refused = SourceRun("ryanair", RunStatus.BLOCKED_403, ranAt = app.clock.instant())
        app.server.pages += ServerChanges(emptyList(), listOf(refused), "x-0-1")
        app.scan.scan()
        assertEquals(RunStatus.BLOCKED_403, app.watches.all().single().lastStatus)
        scanAfter(hours = 1)
        assertEquals(RunStatus.BLOCKED_403, app.watches.all().single().lastStatus)
    }

    @Test
    fun targetCountsApartFromAlertsOfRules() = runBlocking {
        app.watches.save(anywhere.copy(maxPricePln = 300.0))
        app.airline.offers = listOf(app.offer(300.0))
        app.scan.scan()
        app.saved.save(app.offer(300.0))
        val bookmark = app.saved.offers.first().single()
        app.saved.update(bookmark.copy(status = SavedStatus.MONITORED, alertTargetPricePln = 285.0))
        app.airline.offers = listOf(app.offer(280.0))
        scanAfter(hours = 6)
        assertTrue("Twój próg: 285 zł" in app.sent.last().message)
        val sent = app.sent.size
        scanAfter(hours = 6)
        assertEquals(sent, app.sent.size)
    }

    @Test
    fun ruleKeepsExactDatesAndEndsWithThem() = runBlocking {
        val depart = app.offer(0.0).departDate
        val rule = anywhere.copy(exactDepart = depart, exactReturn = depart.plusDays(3))
        app.watches.save(rule)
        assertEquals(depart, app.watches.all().single().toQuery().exactDepart)
        app.airline.offers = listOf(app.offer(200.0))
        app.scan.scan()
        assertEquals(1, app.airline.asked)
        scanAfter(hours = 24 * 30)
        assertEquals(1, app.airline.asked)
    }

    @Test
    fun cheapestOfARuleIsTheNewestPriceOfAFlightStillToDepart() = runBlocking {
        val rule = anywhere.copy(departWeekdays = setOf(app.offer(0.0).departDate.dayOfWeek))
        app.prices.record(listOf(app.offer(90.0), app.offer(250.0, "MLA"), app.offer(80.0, "AGP").copy(origin = "WAW")))
        app.clock.now += Duration.ofHours(5)
        app.prices.record(listOf(app.offer(300.0)))
        val now = app.prices.observeRule(rule).first()
        assertEquals("MLA", now.cheapest?.destination)
        assertEquals(listOf(90.0, 300.0), now.points.map { it.pricePln })
        val otherDay = rule.copy(departWeekdays = setOf(app.offer(0.0).departDate.dayOfWeek.plus(1)))
        assertTrue(app.prices.observeRule(otherDay).first().points.isEmpty())
        app.clock.now += Duration.ofDays(30)
        assertNull(app.prices.observeRule(rule).first().cheapest)
    }

    @Test
    fun ruleWatchesHoursAndOtherWaysBackOnlyWhenAsked() = runBlocking {
        val evening = app.offer(200.0).copy(departTime = LocalTime.of(18, 0))
        val morning = app.offer(150.0, "MLA").copy(departTime = LocalTime.of(6, 0))
        val fromGirona = evening.copy(price = 120.0, returnFrom = "GRO", returnBookingUrl = "https://example.com/back")
        app.prices.record(listOf(evening, morning, fromGirona))
        val rule = anywhere.copy(departHours = HourRange(16, 24))
        assertEquals(200.0, app.prices.observeRule(rule).first().cheapest?.price)
        assertEquals(fromGirona, app.prices.observeRule(rule.copy(openJaw = true)).first().cheapest)
        app.watches.save(rule.copy(openJaw = true))
        assertEquals(HourRange(16, 24), app.watches.all().single().departHours)
        assertTrue(app.watches.all().single().toQuery().openJaw)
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
    fun ideaRemovedWhileItIsBeingSentStaysRemoved() = runBlocking {
        useServer()
        app.ideas.add("Literówka")
        val idea = app.ideas.ideas.first().single().idea
        app.server.answerIdeas = { sent ->
            runBlocking { app.ideas.remove(idea) }
            sent
        }
        app.ideas.sync()
        assertTrue(app.ideas.ideas.first().isEmpty())
        app.server.answerIdeas = { sent -> sent.also { assertTrue(it.single().deleted) } }
        assertTrue(app.ideas.sync())
    }

    @Test
    fun newServerGetsTheIdeasSentToTheOldOne() = runBlocking {
        useServer()
        app.ideas.add("Mapa")
        app.ideas.sync()
        val onNewServer = mutableListOf<Idea>()
        app.server.answerIdeas = { sent -> onNewServer.apply { addAll(sent) }.toList() }
        assertTrue(app.ideas.sync())
        assertEquals(listOf("Mapa"), onNewServer.map { it.text })
        assertTrue(app.ideas.ideas.first().single().synced)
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
    fun joinedTripsKeepTheirTicketsAndStayOutOfThePriceOfARoute() = runBlocking {
        val seen = LocalDate.parse("2026-12-23")
        val flight = Ticket(
            "aviasales",
            "W6",
            "BCN",
            "POZ",
            LocalDateTime.parse("2027-01-17T20:00:00"),
            price = 80.0,
            bookingUrl = "https://example.com",
            foundOn = seen,
        )
        val there = flight.copy(
            sourceId = "ryanair",
            airline = "FR",
            origin = "POZ",
            destination = "BCN",
            foundOn = null,
        )
        val joined = app.offer(150.0).copy(sourceId = "combined", foundOn = seen, tickets = listOf(there, flight))
        app.prices.record(listOf(joined))
        assertEquals(joined, app.prices.latest(joined.offerKey))
        assertEquals(emptyList<Double>(), app.prices.routeHistory(joined, Instant.MAX, false))

        val rule = WatchRule(name = "Barcelona", origins = listOf("POZ"), tripDays = listOf(3), maxPricePln = 300.0)
        assertNull(app.prices.observeRule(rule).first().cheapest)
        app.watches.save(rule.copy(separateTickets = true))
        val saved = app.watches.all().single()
        assertEquals(joined, app.prices.observeRule(saved).first().cheapest)
    }

    @Test
    fun alertAboutAnOldPriceSaysSo() = runBlocking {
        app.watches.save(
            WatchRule(
                name = "Tanio",
                origins = listOf("POZ"),
                tripDays = listOf(3),
                maxPricePln = 300.0,
                minDropVsMedianPct = 0,
            ),
        )
        app.airline.offers = listOf(
            app.offer(150.0).copy(sourceId = "aviasales", airline = "U2", foundOn = LocalDate.parse("2026-12-24")),
        )
        app.scan.scan()
        assertTrue(app.sent.single().message, "cena z czw. 24 gru, sprawdź ją u linii" in app.sent.single().message)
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
        assertNull(backup.import(file.replace(Regex("\"tripDays\": \\[[^]]*]"), "\"tripDays\": []")))
        app.watches.remove(app.watches.all().single().id)
        backup.import(file.replace("\"enabled\": true", "\"enabled\": false"))
        assertFalse(app.watches.all().single().enabled)
    }
}
