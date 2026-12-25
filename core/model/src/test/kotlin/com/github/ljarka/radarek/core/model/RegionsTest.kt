package com.github.ljarka.radarek.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionsTest {
    private fun group(name: String) = Regions.groups.values.flatten().first { it.name == name }

    @Test
    fun everyGroupHasValidAirportsOnceAndFitsTheServerLimit() {
        Regions.groups.values.flatten().forEach { group ->
            assertTrue(group.name, group.name.isNotEmpty() && group.airports.size in 1..400)
            assertEquals(group.name, group.airports.distinct(), group.airports)
            assertTrue(group.name, group.airports.all { Places.airportCode(it) == it && Places.city(it) != it })
        }
    }

    @Test
    fun choiceIsNamedByItsLargestGroups() {
        val chosen = group("Grecja").airports + group("Wyspy Kanaryjskie").airports + "BCN"
        val summary = Regions.summarize(chosen)
        assertEquals(listOf("Grecja", "Wyspy Kanaryjskie"), summary.groups.map { it.name })
        assertEquals(listOf("BCN"), summary.airports)
        val own = AirportGroup("Greckie wakacje", group("Grecja").airports)
        assertEquals("Greckie wakacje", Regions.summarize(chosen, listOf(own)).groups.first().name)
    }

    @Test
    fun peninsulaHasNoIslands() = assertTrue(
        group("Półwysep Iberyjski").airports.none {
            it in
                listOf("TFS", "PMI", "FNC")
        },
    )

    @Test
    fun placesAreFoundWithoutPolishAccents() {
        assertEquals(listOf("LCJ"), Places.find("lodz"))
        assertEquals(listOf("MLA"), Places.find("MLA"))
        assertTrue("LPA" in Places.find("canaria"))
        assertEquals(group("Grecja").airports, Places.find("grec"))
    }
}
