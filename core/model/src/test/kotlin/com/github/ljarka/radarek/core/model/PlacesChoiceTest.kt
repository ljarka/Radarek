package com.github.ljarka.radarek.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesChoiceTest {
    private val empty = PlacesChoice(emptyList(), emptyList(), limit = 30)

    private fun group(kind: RegionKind, name: String) = Regions.groups.getValue(kind).single { it.name == name }

    private val europe = group(RegionKind.CONTINENT, "Europa")
    private val asia = group(RegionKind.CONTINENT, "Azja")
    private val poland = group(RegionKind.COUNTRY, "Polska")

    private fun airport(code: String) = AirportGroup(code, listOf(code))

    private fun PlacesChoice.tap(vararg groups: AirportGroup) = groups.fold(this) { choice, group ->
        checkNotNull(choice.toggled(group)) { group.name }
    }

    @Test
    fun aContinentGivesItsLargestAirports() {
        val chosen = empty.tap(europe).airports
        assertEquals(AirportSizes.largestFirst(europe.airports).take(30), chosen)
        assertTrue("$chosen", chosen.containsAll(listOf("LHR", "CDG", "AMS", "FRA", "MAD")))
    }

    @Test
    fun twoContinentsShareTheLimit() {
        val both = empty.tap(europe, asia)
        assertEquals(AirportSizes.largestFirst(europe.airports + asia.airports).take(30), both.airports)
        assertTrue(both.airports.any(europe.airports::contains) && both.airports.any(asia.airports::contains))
        assertEquals("the second one taken back", empty.tap(europe), both.tap(asia))
    }

    @Test
    fun anAirportTappedByItselfStaysIn() {
        val small = AirportSizes.largestFirst(europe.airports).last()
        listOf(empty.tap(airport(small), europe, asia), empty.tap(europe, asia, airport(small))).forEach {
            assertTrue(small in it.airports)
            assertEquals(30, it.airports.size)
        }
    }

    @Test
    fun anAirportTakenOutMakesRoomForTheNext() {
        val without = empty.tap(europe, airport("LHR")).airports
        assertTrue("LHR" !in without)
        assertEquals(30, without.size)
    }

    @Test
    fun aCountryCanBeTakenOutOfItsContinent() {
        val without = empty.tap(europe, poland)
        assertTrue(without.covered.none(poland.airports::contains))
        assertEquals(30, without.airports.size)
        assertEquals(europe.airports.toSet(), without.tap(poland).covered)
    }

    @Test
    fun onlySingleAirportsCanFillTheLimit() {
        val full = empty.tap(*europe.airports.take(30).map(::airport).toTypedArray())
        assertNull(full.toggled(airport(europe.airports.last())))
        assertNull(full.toggled(asia))
        assertEquals(29, full.tap(airport(europe.airports.first())).airports.size)
    }

    @Test
    fun aSavedChoiceIsReadBack() {
        listOf(empty.tap(europe), empty.tap(europe, asia), empty.tap(poland), empty.tap(poland, airport("BER")))
            .forEach { choice ->
                val again = PlacesChoice.of(choice.airports, limit = 30)
                assertEquals(choice.areas.toSet(), again.areas.toSet())
                assertEquals(choice.airports.toSet(), again.airports.toSet())
            }
        val small = AirportSizes.largestFirst(europe.airports).last()
        val mixed = PlacesChoice.of(empty.tap(asia, europe, airport(small)).airports, limit = 30)
        assertEquals(setOf(asia, europe), mixed.areas.toSet())
        assertEquals(listOf(small), mixed.singles)
        val byHand = AirportSizes.largestFirst(europe.airports).takeLast(30)
        assertTrue(PlacesChoice.of(byHand, limit = 30).singles.isNotEmpty())
    }

    @Test
    fun withoutALimitEverythingIsIn() =
        assertEquals(europe.airports.toSet(), PlacesChoice.of(emptyList()).tap(europe).airports.toSet())

    @Test
    fun everyAirportHasASize() = assertEquals(Places.airports.toSet(), AirportSizes.known)
}
