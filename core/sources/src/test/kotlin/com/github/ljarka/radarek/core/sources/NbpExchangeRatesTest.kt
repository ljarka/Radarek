package com.github.ljarka.radarek.core.sources

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NbpExchangeRatesTest {
    private class MovingClock(var now: Instant) : Clock() {
        override fun instant(): Instant = now
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
    }

    private val server = MockWebServer()
    private val clock = MovingClock(Instant.parse("2026-12-25T12:00:00Z"))
    private val http = PoliteHttpClient(OkHttpClient(), pauseMillis = 0L..0L)
    private val rates = NbpExchangeRates(http, clock, server.url("/"))
    private val table = checkNotNull(javaClass.getResource("/nbp/table_a.json")).readText()

    @After
    fun tearDown() = server.shutdown()

    @Test
    fun ratesAreDownloadedOnceAndKept() = runBlocking {
        server.enqueue(MockResponse().setBody(table))
        assertEquals(4.25, rates.plnFor("EUR"))
        assertEquals(3.6012, rates.plnFor("USD"))
        assertNull(rates.plnFor("XXX"))
        assertEquals(1, server.requestCount)
    }

    @Test
    fun oldRatesServeWhenTheBankDoesNotAnswer() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        assertNull(rates.plnFor("EUR"))
        assertNull(rates.plnFor("EUR"))
        assertEquals(1, server.requestCount)
        clock.now += Duration.ofMinutes(6)
        server.enqueue(MockResponse().setBody(table))
        assertEquals(4.25, rates.plnFor("EUR"))
        clock.now += Duration.ofDays(1)
        server.enqueue(MockResponse().setBody("<html>"))
        assertEquals(4.25, rates.plnFor("EUR"))
    }
}
