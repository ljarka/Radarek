package com.github.ljarka.radarek.core.domain

import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LimitSuggestionTest {
    private val start = Instant.parse("2026-12-01T10:00:00Z")

    private fun suggest(vararg days: Int, now: Double? = null) = LimitSuggestion.from(
        days.mapIndexed { day, price -> PricePoint(start + Duration.ofDays(day.toLong()), price.toDouble()) },
        now,
        ZoneOffset.UTC,
    )

    @Test
    fun withoutPricesThereIsNoSuggestion() {
        assertNull(suggest())
        assertNull("Old readings of a few days say nothing", suggest(3000, 2900))
    }

    @Test
    fun firstDaysStayATenthBelowTheCheapestNow() {
        val found = checkNotNull(suggest(3000, 2844, now = 2844.0))
        assertEquals(2550.0, found.limit, 0.0)
        assertNull(found.usual)
        assertEquals(2, found.daysSeen)
        assertEquals(65.0, checkNotNull(suggest(75, now = 75.0)).limit, 0.0)
    }

    @Test
    fun laterItIsAPriceReachedOnEveryFourthDay() {
        val found = checkNotNull(suggest(3100, 2500, 3200, 3000, 2612, 3300, 3100, 3150, now = 3100.0))
        assertEquals(2620.0, found.limit, 0.0)
        assertEquals(2, found.daysWithinLimit)
        assertEquals(8, found.daysSeen)
        assertEquals(3100.0, found.usual)
        assertEquals(2500.0, found.lowest, 0.0)
    }

    @Test
    fun steadyPricesDoNotSuggestTheUsualPrice() {
        val found = checkNotNull(suggest(1000, 1000, 1000, 1000, 1000, 1000, 800, 1000, 1000, 1000, 990, 990))
        assertEquals(900.0, found.limit, 0.0)
        assertEquals("Never below what was seen", 1000.0, checkNotNull(suggest(*IntArray(7) { 1000 })).limit, 0.0)
    }

    @Test
    fun manyReadingsOfOneDayAreOneDay() {
        val points = List(20) { PricePoint(start + Duration.ofMinutes(it.toLong()), 500.0 + it) }
        val found = checkNotNull(LimitSuggestion.from(points, 500.0, ZoneOffset.UTC))
        assertEquals(1, found.daysSeen)
        assertNull(found.usual)
    }
}
