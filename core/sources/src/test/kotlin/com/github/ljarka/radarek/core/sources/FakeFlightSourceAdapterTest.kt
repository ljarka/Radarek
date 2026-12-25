package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceTrust
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeFlightSourceAdapterTest {
    private val adapter = FakeFlightSourceAdapter(Clock.fixed(Instant.parse("2026-12-25T12:00:00Z"), ZoneOffset.UTC))

    @Test
    fun offersAreMarkedAsTestDataAndRepeatable() = runBlocking {
        val query = SearchQuery(origins = listOf("WAW"), destinations = listOf("BCN", "AGP"))
        val first = adapter.search(query).offers
        assertTrue(first.isNotEmpty() && first.all { it.isTestData && it.offerKey.startsWith("TEST_") })
        assertEquals(first, adapter.search(query).offers)
        assertEquals(SourceTrust.TEST_DATA, adapter.info.trust)
    }
}
