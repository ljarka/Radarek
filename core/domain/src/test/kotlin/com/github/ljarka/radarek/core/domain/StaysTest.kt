package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.model.StayReason
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaysTest {
    private val stay = Stay(
        "a", "Willa", place = "Zakopane", lat = 49.3, lon = 19.9, rating = 4.5, reviews = 100,
        checkIn = LocalDate.parse("2027-03-05"), nights = 2, total = 360.0, perNight = 180.0,
        similarPerNight = 240.0, similarCount = 6, amenities = listOf(StayAmenity.PARKING),
    )
    private val watch = StayWatch("w", StayWatchKind.PLACE, "Willa")

    @Test
    fun filtersLeaveUnratedPlacesUntilSomebodyAsksForARating() {
        val unrated = stay.copy(rating = null)
        assertTrue(StayFilter().matches(unrated))
        assertFalse(StayFilter(minRating = 4.0).matches(unrated))
        assertTrue(StayFilter(minRating = 4.5, maxPerNight = 180.0).matches(stay))
        assertFalse(StayFilter(maxPerNight = 179.0).matches(stay))
        assertFalse(StayFilter(amenities = setOf(StayAmenity.POOL)).matches(stay))
        assertFalse(StayFilter(breakfast = true).matches(stay))
        assertFalse(StayFilter(freeCancellation = true).matches(stay))
    }

    @Test
    fun percentsNeedAComparison() {
        assertEquals(25.0, stay.belowSimilarPct()!!, 0.01)
        assertNull(stay.belowUsualPct())
        assertNull(stay.copy(similarPerNight = null).belowSimilarPct())
    }

    @Test
    fun sortsByDealPriceAndRating() {
        val cheap = stay.copy(id = "cheap", perNight = 90.0, rating = 2.0, similarPerNight = 200.0)
        val dear = stay.copy(id = "dear", perNight = 300.0, rating = 5.0, similarPerNight = null)
        val oneGuest = stay.copy(id = "one", perNight = 250.0, rating = 5.0, reviews = 1, similarPerNight = 250.0)
        val all = listOf(oneGuest, dear, cheap, stay)
        assertEquals(listOf("a", "cheap", "one", "dear"), all.sortedFor(StaySort.DEAL).map { it.id })
        assertEquals(listOf("cheap", "a", "one", "dear"), all.sortedFor(StaySort.PRICE).map { it.id })
        assertEquals(listOf("dear", "a", "cheap", "one"), all.sortedFor(StaySort.RATING).map { it.id })
    }

    @Test
    fun newsIsToldOnce() {
        assertFalse("nothing to compare with", watch.isNews(stay, null, emptyList()))
        assertFalse("5% is not a drop", watch.isNews(stay, null, listOf(190.0)))
        assertTrue(watch.isNews(stay, null, listOf(210.0)))
        assertTrue(watch.isNews(stay.copy(reason = StayReason.BELOW_USUAL), null, emptyList()))
        assertFalse(watch.isNews(stay, 180.0, listOf(210.0)))
        assertTrue(watch.isNews(stay, 200.0, listOf(210.0)))
        assertFalse(watch.isNews(stay.copy(perNight = null), null, listOf(210.0)))
    }

    @Test
    fun aLimitDecidesAlone() {
        val limited = watch.copy(maxPerNight = 200.0)
        assertTrue(limited.isNews(stay, null, emptyList()))
        assertFalse(limited.isNews(stay, 185.0, emptyList()))
        assertFalse(limited.copy(maxPerNight = 150.0).isNews(stay, null, listOf(400.0)))
    }
}
