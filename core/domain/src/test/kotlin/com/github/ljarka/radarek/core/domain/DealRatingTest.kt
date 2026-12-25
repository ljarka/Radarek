package com.github.ljarka.radarek.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DealRatingTest {
    private val history = List(10) { 280.0 + it * 5 } // median 302.5

    private fun level(price: Double) = DealRating.of(price, history, neededSamples = 10, daysSeen = 10).level

    @Test
    fun `level follows the distance from the median`() {
        assertEquals(DealLevel.GREAT, level(200.0))
        assertEquals(DealLevel.GOOD, level(260.0))
        assertEquals(DealLevel.FAIR, level(300.0))
        assertEquals(DealLevel.HIGH, level(340.0))
    }

    @Test
    fun `few prices give an uncertain rating`() {
        val rating = DealRating.of(200.0, history.take(4), neededSamples = 10, daysSeen = 10)
        assertEquals(DealLevel.GREAT, rating.level)
        assertFalse(rating.certain)
        assertFalse(rating.isLowest)
    }

    @Test
    fun `hardly any prices give no rating`() {
        val rating = DealRating.of(200.0, history.take(3), neededSamples = 10, daysSeen = 10)
        assertEquals(DealLevel.UNKNOWN, rating.level)
        assertNull(rating.dropPct)
        assertEquals(DealLevel.UNKNOWN, DealRating.of(200.0, emptyList(), 10, daysSeen = 0).level)
    }

    @Test
    fun `lowest price is recognised with enough history`() {
        assertTrue(DealRating.of(280.0, history, 10, daysSeen = 10).isLowest)
        assertFalse(DealRating.of(281.0, history, 10, daysSeen = 10).isLowest)
    }

    @Test
    fun `many prices read on one day are only a hint`() {
        val rating = DealRating.of(200.0, history, neededSamples = 10, daysSeen = 1)
        assertEquals(DealLevel.GREAT, rating.level)
        assertTrue(rating.enoughSamples)
        assertFalse(rating.certain)
        assertFalse(rating.isLowest)
    }
}
