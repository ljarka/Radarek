package com.github.ljarka.radarek.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorldMapTest {
    private val fine = read("world_fine.bin")
    private val coarse = read("world_coarse.bin")

    private fun read(name: String) = File("src/main/res/raw/$name").inputStream().use(WorldShapes::read)

    private fun pick(level: MapLevel, lat: Double, lon: Double, reach: Float = 0.5f) =
        level.pick(GeoPoint(lat, lon).onMap(), reach, fine)?.airports.orEmpty()

    private fun airports(kind: RegionKind, name: String) =
        Regions.groups.getValue(kind).single { it.name == name }.airports.toSet()

    @Test
    fun shapesAndAppNameTheSamePlaces() {
        assertEquals(Regions.zones.keys, fine.marks.keys)
        assertTrue(Regions.zones.keys.containsAll(coarse.marks.keys))
        MapLevel.entries.mapNotNull {
            it.kind
        }.flatMap { Regions.onMap.getValue(it) }.forEach { assertNotNull(it.name, fine.markOf(it)) }
    }

    @Test
    fun airportsLieInTheirCountries() = (Places.airports - "BSL").forEach { code ->
        // Basel's airport is in France
        val at = checkNotNull(Places.point(code)) { code }
        val zone = Regions.zones.entries.single { code in it.value }.key
        // Tapping an airport must never mean a neighbouring country.
        val land = fine.landAt(at.onMap())
        assertTrue("$code is in ${land?.zone}, not $zone", land == null || land.zone == zone)
    }

    @Test
    fun tapMeansWhatTheLevelSays() {
        assertEquals(listOf("POZ"), pick(MapLevel.AIRPORT, 52.5, 16.9))
        assertEquals(emptyList<String>(), pick(MapLevel.AIRPORT, 49.5, 32.0))
        assertEquals(airports(RegionKind.COUNTRY, "Polska"), pick(MapLevel.COUNTRY, 52.0, 19.0).toSet())
        assertEquals(airports(RegionKind.REGION, "Półwysep Iberyjski"), pick(MapLevel.REGION, 40.0, -5.0).toSet())
        assertEquals(airports(RegionKind.CONTINENT, "Europa"), pick(MapLevel.CONTINENT, 52.0, 19.0).toSet())
    }

    @Test
    fun countryOutsideEveryRegionStandsForItself() {
        assertEquals(airports(RegionKind.COUNTRY, "Polska"), pick(MapLevel.REGION, 52.0, 19.0).toSet())
        assertEquals(airports(RegionKind.ARCHIPELAGO, "Wyspy Kanaryjskie"), pick(MapLevel.REGION, 28.3, -16.6).toSet())
    }

    @Test
    fun openSeaAndCountriesWithoutFlightsMeanNothing() {
        assertEquals(emptyList<String>(), pick(MapLevel.COUNTRY, 40.0, -40.0))
        assertEquals(emptyList<String>(), pick(MapLevel.COUNTRY, 55.0, 60.0))
    }

    @Test
    fun smallIslandIsChosenByTheWaterAroundIt() =
        assertEquals(listOf("MLA"), pick(MapLevel.COUNTRY, 35.75, 14.7, reach = 1.5f))

    @Test
    fun mainlandIsNotPaintedWithItsIslands() {
        val canary = airports(RegionKind.ARCHIPELAGO, "Wyspy Kanaryjskie").toList()
        assertEquals(setOf("Wyspy Kanaryjskie"), chosenZones(canary))
    }

    /** Zones on both sides of the drawn lines. */
    private fun List<Border>.sides() = map { setOf(it.zone, it.other) }.toSet()

    @Test
    fun linesFollowTheLevel() {
        val inside = setOf<String?>("Hiszpania", "Portugalia")
        val abroad = setOf<String?>("Hiszpania", "Francja")
        val continents = setOf<String?>("Bułgaria", "Turcja")
        val byCountry = fine.borders.around(MapLevel.COUNTRY).sides()
        assertTrue(byCountry.containsAll(listOf(inside, abroad)))
        val byRegion = fine.borders.around(MapLevel.REGION).sides()
        assertTrue(inside !in byRegion && abroad in byRegion)
        val byContinent = fine.borders.around(MapLevel.CONTINENT).sides()
        assertTrue(inside !in byContinent && abroad !in byContinent)
        assertTrue(continents in byCountry)
        assertTrue("a coast is a border", setOf("Hiszpania", null) in byContinent)
    }

    @Test
    fun chosenPartOfARegionHasItsOwnLine() {
        val lines = fine.borders.aroundChosen(MapLevel.CONTINENT, setOf("Polska", "Niemcy")).sides()
        assertTrue(setOf<String?>("Polska", "Czechy") in lines)
        assertTrue("together they are one area", setOf<String?>("Polska", "Niemcy") !in lines)
        assertTrue(
            setOf<String?>("Polska", "Niemcy") in
                fine.borders.aroundChosen(MapLevel.COUNTRY, setOf("Polska", "Niemcy")).sides(),
        )
    }

    @Test
    fun closeAirportsAreTogetherOnlyFromFarAway() {
        val airports = Places.airports.map { MapAirport(it, it, checkNotNull(Places.point(it)), it == "WMI") }
        assertTrue(airports.clustered(dpPerUnit = 16f).all { it.airports.size == 1 })
        val far = airports.clustered(dpPerUnit = 2f)
        assertEquals(airports.toSet(), far.flatMap { it.airports }.toSet())
        val warsaw = far.single { cluster -> cluster.airports.any { it.code == "WMI" } }
        assertTrue(warsaw.airports.any { it.code == "WAW" })
        assertEquals("1/${warsaw.airports.size}", warsaw.text)
        far.flatMapIndexed { i, a -> far.drop(i + 1).map { b -> (a.at.onMap() - b.at.onMap()).getDistance() } }
            .forEach { assertTrue("bubbles overlap", it > 17f) }
    }

    @Test
    fun chosenAirportsFitOnTheScreen() {
        val size = Size(900f, 400f)
        val points = listOf("POZ", "LIS", "HER").map { checkNotNull(Places.point(it)) }
        val frame = MapFrame.fit(points, size, padding = 60f, maxScale = 50f)
        points.map { frame.toScreen(it.onMap(), size) }.forEach {
            assertTrue("$it", it.x in 59f..841f && it.y in 59f..341f)
        }
    }

    @Test
    fun nothingChosenShowsTheWholeWorld() {
        val size = Size(900f, 400f)
        val frame = MapFrame.fit(emptyList(), size, padding = 60f, maxScale = 50f)
        val shown = frame.visible(size)
        assertTrue(shown.left <= 0f && shown.right >= WORLD)
    }

    @Test
    fun degreesSurviveTheMap() {
        val back = geoPoint(Offset(mapX(16.83), mapY(52.42)))
        assertEquals(52.42, back.lat, 0.01)
        assertEquals(16.83, back.lon, 0.01)
    }
}
