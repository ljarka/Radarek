package com.github.ljarka.radarek.core.model

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClimateTest {
    private val poland = Regions.groups.getValue(RegionKind.COUNTRY).single { it.name == "Polska" }.airports

    @Test
    fun everyAirportHasTwelveMonths() = Places.airports.forEach { code ->
        (1..12).forEach { assertNotNull("$code $it", Climate.typical(listOf(code), listOf(it))) }
    }

    @Test
    fun winterIsColdInPolandAndNotInTheCanaries() {
        val winter = checkNotNull(Climate.typical(poland, listOf(12, 1, 2)))
        assertEquals(Sky.SNOW, winter.sky)
        assertTrue("$winter", winter.low < 0 && winter.high < 8)
        val canaries = checkNotNull(Climate.typical(listOf("TFS", "LPA"), listOf(1)))
        assertEquals(Sky.SUN, canaries.sky)
        assertTrue("$canaries", canaries.high > 17)
        assertEquals(Sky.RAINY_SEASON, Climate.typical(listOf("BKK"), listOf(9))?.sky)
    }

    @Test
    fun placesAndMonthsTooDifferentHaveNoCommonWeather() {
        assertNull(Climate.typical(emptyList(), listOf(1)))
        assertNull(Climate.typical(listOf("HEL", "AGP"), listOf(1)))
        assertNull(Climate.typical(poland, (1..12).toList()))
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
