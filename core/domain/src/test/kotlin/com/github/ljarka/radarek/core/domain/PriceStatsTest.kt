package com.github.ljarka.radarek.core.domain

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriceStatsTest {
    private val now = Instant.parse("2026-12-25T12:00:00Z")

    private fun daysAgo(days: Long, price: Double) = PricePoint(now - Duration.ofDays(days), price)

    @Test
    fun medianOfOddNumberOfPricesIsTheMiddleOne() {
        assertEquals(200.0, median(listOf(900.0, 100.0, 200.0))!!, 0.0)
    }

    @Test
    fun medianOfEvenNumberOfPricesIsTheMeanOfTheMiddleTwo() {
        assertEquals(250.0, median(listOf(100.0, 300.0, 200.0, 900.0))!!, 0.0)
    }

    @Test
    fun medianOfTheSmallestSamples() {
        assertNull(median(emptyList()))
        assertEquals(150.0, median(listOf(150.0))!!, 0.0)
    }

    @Test
    fun medianUsesSixtyDaysButTheLowUsesEverything() {
        val stats = PriceStats.from(listOf(daysAgo(61, 50.0), daysAgo(60, 300.0), daysAgo(1, 200.0)), now)
        assertEquals(2, stats.samples)
        assertEquals(250.0, stats.median!!, 0.0)
        assertEquals(50.0, stats.allTimeLow!!, 0.0)
    }

    @Test
    fun changeComparesTheTwoNewestReadings() {
        assertEquals(
            -60.0,
            PriceStats.from(listOf(daysAgo(1, 240.0), daysAgo(3, 100.0), daysAgo(2, 300.0)), now).changeVsPrevious!!,
            0.0,
        )
        assertNull(PriceStats.from(listOf(daysAgo(1, 240.0)), now).changeVsPrevious)
    }

    @Test
    fun dropIsNegativeAboveTheMedian() {
        assertEquals(25.0, dropVsMedianPct(300.0, 400.0), 0.0)
        assertEquals(-50.0, dropVsMedianPct(600.0, 400.0), 0.0)
        assertEquals(0.0, dropVsMedianPct(100.0, 0.0), 0.0)
    }
}
