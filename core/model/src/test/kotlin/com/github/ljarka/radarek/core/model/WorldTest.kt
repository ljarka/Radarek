package com.github.ljarka.radarek.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldTest {
    @Test
    fun everyInhabitedContinentIsThere() {
        val continents = Regions.groups.getValue(RegionKind.CONTINENT)
        assertEquals(
            listOf("Europa", "Azja", "Afryka", "Ameryka Północna", "Ameryka Południowa", "Australia i Oceania"),
            continents.map { it.name },
        )
        listOf("australia" to "SYD", "brazylia" to "GIG", "nowa zelandia" to "AKL", "peru" to "CUZ")
            .forEach { (text, airport) -> assertTrue(text, airport in Places.find(text)) }
    }

    @Test
    fun noAirportIsInTwoCountries() {
        val all = Regions.groups.getValue(RegionKind.COUNTRY).flatMap { it.airports }
        assertEquals(all.size, all.toSet().size)
        assertEquals(all.toSet(), Places.airports.toSet())
    }

    @Test
    fun onlyWhereDirectFlightsAreRareIsFar() {
        fun far(vararg to: String) = SearchQuery(destinations = to.toList()).isFar
        assertTrue(far("SYD", "GRU", "BKK", "JFK", "CPT"))
        listOf("DXB", "TFS", "SID", "BCN").forEach { assertFalse(it, far(it)) }
        assertFalse("one of them is near", far("SYD", "BCN"))
        assertFalse("anywhere", far())
        assertEquals(15_600.0, Places.point("WAW")!!.distanceTo(Places.point("SYD")!!), 100.0)
    }

    @Test
    fun clearedFiltersKeepPlacesDatesAndChangesToFarPlaces() {
        val near =
            SearchQuery(destinations = listOf("BCN"), monthsAhead = 2, minTripDays = 3, departHours = HourRange(6, 18))
        val filtered = near.copy(
            openJaw = true,
            directOnly = false,
            maxPricePln = 99.0,
            passengers = 2,
            airlines = setOf("FR"),
        )
        assertEquals(near, filtered.withoutFilters())
        val far = SearchQuery(destinations = listOf("GRU"), directOnly = false)
        assertEquals(far, far.withoutFilters())
        assertEquals(far, far.copy(directOnly = true, separateTickets = true).withoutFilters())
    }
}
