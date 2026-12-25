package com.github.ljarka.radarek.core.model

import java.time.LocalDate
import java.time.Month
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimateTest {
    private val poland = Regions.groups.getValue(RegionKind.COUNTRY).single { it.name == "Polska" }.airports

    private fun one(airports: Collection<String>, months: Collection<Int>) =
        Climate.typical(airports, months).single().weather

    @Test
    fun everyAirportHasTwelveMonths() = Places.airports.forEach { code ->
        (1..12).forEach { assertEquals("$code $it", 1, Climate.typical(listOf(code), listOf(it)).size) }
    }

    @Test
    fun winterIsColdInPolandAndNotInTheCanaries() {
        val winter = one(poland, listOf(12, 1, 2))
        assertEquals(Sky.SNOW, winter.sky)
        assertTrue("$winter", winter.low < 0 && winter.high < 8)
        val canaries = one(listOf("TFS", "LPA"), listOf(1))
        assertEquals(Sky.SUN, canaries.sky)
        assertTrue("$canaries", canaries.high > 17)
        assertEquals(Sky.RAINY_SEASON, one(listOf("BKK"), listOf(9)).sky)
    }

    @Test
    fun placesOrMonthsTooDifferentShowTheColdestAndTheWarmest() {
        assertTrue(Climate.typical(emptyList(), listOf(1)).isEmpty())
        val states = Regions.groups.getValue(RegionKind.COUNTRY).single { it.name == "Stany Zjednoczone" }.airports
        val winter = Climate.typical(states, listOf(1, 2, 3))
        assertEquals(listOf("ORD", "MIA"), winter.map { it.airport })
        assertTrue("$winter", winter[0].weather.low < 0 && winter[1].weather.high > 20)
        val year = Climate.typical(poland, (1..12).toList())
        assertEquals(listOf(Month.JANUARY, Month.JULY), year.map { it.month })
    }

    @Test
    fun monthsOnlyTouchedByTheDatesDoNotCount() {
        val today = LocalDate.parse("2026-12-27")
        assertEquals(listOf(1, 2, 3), SearchQuery(monthsAhead = 3).months(today))
        val exact = SearchQuery(
            exactDepart = LocalDate.parse("2027-01-30"),
            exactReturn = LocalDate.parse("2027-02-04"),
        )
        assertEquals(listOf(2), exact.months(today))
    }
}
