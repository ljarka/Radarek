package com.github.ljarka.radarek.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TravelWarningsTest {
    @Test
    fun dangerousCountriesAreNamed() {
        assertEquals(emptyList<TravelWarning>(), TravelWarnings.of(listOf("POZ", "SYD", "DOH")))
        assertEquals(listOf(TravelWarning(listOf("Rosja"), flights = true)), TravelWarnings.of(listOf("SVO", "LED")))
        assertEquals(
            listOf(TravelWarning(listOf("Ukraina"), false), TravelWarning(listOf("Kuba", "Iran"), true)),
            TravelWarnings.of(listOf("HAV", "LWO", "IKA")),
        )
    }

    @Test
    fun everyDangerousCountryIsOnTheList() =
        assertEquals(27, TravelWarnings.airports.mapNotNull(Regions::countryOf).distinct().size)

    @Test
    fun aContinentTakesSafeAirportsFirst() {
        val europe = Regions.groups.getValue(RegionKind.CONTINENT).single { it.name == "Europa" }.airports
        assertTrue("SVO" in europe)
        val chosen = PlacesChoice(emptyList(), emptyList(), MAX_ORIGINS).toggled(AirportGroup("Europa", europe))
        assertTrue(TravelWarnings.of(checkNotNull(chosen).airports).isEmpty())
    }
}
