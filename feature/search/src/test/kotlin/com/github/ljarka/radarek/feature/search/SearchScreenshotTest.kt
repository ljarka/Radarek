package com.github.ljarka.radarek.feature.search

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import com.github.ljarka.radarek.core.data.AppSettings
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.Climate
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.MAX_ORIGINS
import com.github.ljarka.radarek.core.model.PlacesChoice
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.Sky
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.TypicalWeather
import com.github.ljarka.radarek.core.model.Weather
import com.github.ljarka.radarek.core.model.withoutFilters
import com.github.ljarka.radarek.core.testing.TallScreen
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import com.github.ljarka.radarek.core.ui.component.PlacesContent
import com.github.ljarka.radarek.core.ui.component.PlacesMode
import com.github.ljarka.radarek.core.ui.component.PlacesShortcuts
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.map.MapLevel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val at = Instant.parse("2026-12-25T12:00:00Z")
    private val defaults = AppSettings()
    private val form = SearchUiState(
        presets = defaults.presets,
        groups = defaults.airportGroups,
        homeAirports = defaults.homeAirports,
        weatherFrom = listOf(TypicalWeather(Weather(Sky.SNOW, -4, 8))),
    )

    private fun offer(origin: String, destination: String, price: Double) = FlightOffer(
        sourceId = "ryanair",
        airline = "FR",
        origin = origin,
        destination = destination,
        departDate = LocalDate.parse("2027-01-14"),
        returnDate = LocalDate.parse("2027-01-17"),
        departTime = LocalTime.of(6, 35),
        returnTime = LocalTime.of(21, 10),
        price = price,
        bookingUrl = "https://example.com",
        fetchedAt = at,
    )

    private fun rated(offer: FlightOffer, usual: Double, samples: Int, days: Int = samples) =
        RatedOffer(offer, 200.0, DealRating.of(offer.price, List(samples) { usual + it }, 10, days))

    private fun FlightOffer.on(depart: String) =
        LocalDate.parse(depart).let { copy(departDate = it, returnDate = it.plusDays(5)) }

    private val barcelona = offer("POZ", "BCN", 189.0)
    private val malta = offer("BER", "MLA", 250.75).copy(originalPrice = 59.0, originalCurrency = "EUR")
    private val results = form.copy(
        formOpen = false,
        query = SearchQuery(),
        results = SearchResults(
            offers = listOf(
                rated(barcelona, usual = 290.0, samples = 24),
                rated(offer("POZ", "BCN", 214.0).on("2027-01-21"), usual = 290.0, samples = 24),
                rated(offer("WAW", "BCN", 233.0).on("2027-01-28"), usual = 290.0, samples = 24),
                rated(malta, usual = 285.0, samples = 6),
                rated(
                    offer("POZ", "BCN", 298.0)
                        .copy(returnFrom = "GRO", returnTo = "BER", returnBookingUrl = "https://example.com/back"),
                    usual = 380.0,
                    samples = 12,
                    days = 1,
                ),
                rated(offer("WMI", "BGY", 329.0), usual = 260.0, samples = 30),
                rated(
                    offer("WAW", "BGY", 341.0)
                        .copy(sourceId = "aviasales", airline = "W6", foundOn = LocalDate.parse("2026-12-24")),
                    usual = 260.0,
                    samples = 30,
                ),
                rated(offer("WMI", "ALC", 340.0), usual = 260.0, samples = 2),
            ),
            runs = listOf(SourceRun("ryanair", RunStatus.OK, 4, ranAt = at)),
        ),
        savedKeys = setOf(barcelona.offerKey),
    )
    private val failed = form.copy(
        formOpen = false,
        results = SearchResults(
            emptyList(),
            listOf(SourceRun("ryanair", RunStatus.BLOCKED_403, httpCode = 403, errorMessage = "HTTP 403", ranAt = at)),
            BrokenConnection(ConnectionProblem.SOURCES_SILENT, throughServer = false),
        ),
        sourceNames = mapOf("ryanair" to "Ryanair"),
    )

    @Test
    fun form() = paparazzi.snap(device = TallScreen) { HomeContent(form, SearchActions()) }

    @Test
    fun formDark() = paparazzi.snap(dark = true) { HomeContent(form, SearchActions()) }

    @Test
    fun results() = paparazzi.snap(device = TallScreen) { HomeContent(results, SearchActions()) }

    @Test
    fun resultsDark() = paparazzi.snap(dark = true) { HomeContent(results, SearchActions()) }

    @Test
    fun blockedSource() = paparazzi.snap { HomeContent(failed, SearchActions()) }

    @Test
    fun blockedSourceDark() = paparazzi.snap(dark = true) { HomeContent(failed, SearchActions()) }

    private val australia = SearchQuery(destinations = listOf("SYD", "MEL", "BNE", "PER"), directOnly = false)

    @Test
    fun farAway() = paparazzi.snap { HomeContent(form.copy(query = australia), SearchActions()) }

    private fun warned(vararg airports: String) = airports.toList().let {
        form.copy(query = SearchQuery(destinations = it), weatherTo = Climate.typical(it, listOf(1)))
    }

    @Test
    fun warningForOneCountry() = paparazzi.snap { HomeContent(warned("SVO", "LED"), SearchActions()) }

    @Test
    fun warningsDark() = paparazzi.snap(dark = true) {
        HomeContent(warned("LWO", "SVO", "HAV", "TLV"), SearchActions())
    }

    @Test
    fun farAwayWithoutTheServerDark() = paparazzi.snap(dark = true) {
        val nothing = SearchResults(emptyList(), listOf(SourceRun("ryanair", RunStatus.EMPTY, ranAt = at)))
        val query = australia.copy(directOnly = true)
        HomeContent(form.copy(formOpen = false, query = query, results = nothing), SearchActions())
    }

    private fun empty(query: SearchQuery, run: SourceRun) =
        form.copy(formOpen = false, query = query, results = SearchResults(emptyList(), listOf(run)))

    private fun broken(problem: ConnectionProblem, detail: String? = null, offers: List<RatedOffer> = emptyList()) =
        form.copy(
            formOpen = false,
            query = filtered,
            results = SearchResults(
                offers,
                listOf(SourceRun("server", RunStatus.NETWORK_ERROR, errorMessage = detail, ranAt = at)),
                BrokenConnection(problem, detail),
            ),
        )

    @Test
    fun noInternet() = paparazzi.snap { HomeContent(broken(ConnectionProblem.NO_INTERNET), SearchActions()) }

    @Test
    fun noServerDark() = paparazzi.snap(dark = true) {
        val message = "Telefon nie może znaleźć serwera. Jeśli masz w telefonie Tailscale, sprawdź, czy jest połączony."
        HomeContent(broken(ConnectionProblem.SERVER_SILENT, message), SearchActions())
    }

    @Test
    fun noInternetWithEarlierPrices() = paparazzi.snap {
        val earlier = listOf(rated(barcelona, usual = 290.0, samples = 24))
        HomeContent(broken(ConnectionProblem.NO_INTERNET, offers = earlier), SearchActions())
    }

    @Test
    fun nothingForTheseFilters() = paparazzi.snap {
        HomeContent(empty(filtered, SourceRun("ryanair", RunStatus.EMPTY, ranAt = at)), SearchActions())
    }

    private val filtered = SearchQuery(destinations = listOf("BCN"), maxPricePln = 100.0, airlines = setOf("FR"))

    @Test
    fun onlyChangedFiltersAreCounted() {
        assertEquals("Changes to far places are not the user's choice", 0, australia.activeFilters())
        assertEquals(1, australia.copy(directOnly = true).activeFilters())
        assertEquals(2, filtered.activeFilters())
        assertEquals(0, filtered.withoutFilters().activeFilters())
    }

    @Test
    fun activeFilters() = paparazzi.snap { Surface { SheetContent(FormSheet.FILTERS, filtered, true) {} } }

    @Test
    fun dates() = paparazzi.snap { Surface { SheetContent(FormSheet.DATES, SearchQuery(), true) {} } }

    @Test
    fun filters() = paparazzi.snap { Surface { SheetContent(FormSheet.FILTERS, SearchQuery(), true) {} } }

    private val greeceAndMalta = Regions.find("grecja").first().airports + "MLA"

    private val shortcuts = PlacesShortcuts(groups = defaults.airportGroups, onSaveGroup = {})

    @Composable
    private fun Places(text: String) =
        Surface { PlacesContent(RouteEnd.TO, greeceAndMalta, {}, {}, startText = text, shortcuts = shortcuts) }

    @Test
    fun places() = paparazzi.snap { Places("") }

    @Test
    fun placesDark() = paparazzi.snap(dark = true) { Places("") }

    @Test
    fun placesFound() = paparazzi.snap { Places("wysp") }

    @Composable
    private fun PlacesOnMap(end: RouteEnd, airports: List<String>) =
        Surface { PlacesContent(end, airports, {}, {}, startMode = PlacesMode.MAP) }

    @Test
    fun mapTo() = paparazzi.snap { PlacesOnMap(RouteEnd.TO, greeceAndMalta) }

    @Test
    fun mapToDark() = paparazzi.snap(dark = true) { PlacesOnMap(RouteEnd.TO, greeceAndMalta) }

    @Test
    fun mapRegion() = paparazzi.snap {
        val balkans = Regions.groups.getValue(RegionKind.REGION).first { it.name == "Bałkany" }.airports
        Surface {
            PlacesContent(RouteEnd.TO, balkans, {}, {}, startMode = PlacesMode.MAP, startLevel = MapLevel.REGION)
        }
    }

    @Test
    fun mapContinentDark() = paparazzi.snap(dark = true) {
        Surface {
            PlacesContent(RouteEnd.TO, listOf("NRT", "TIA"), {
            }, {}, startMode = PlacesMode.MAP, startLevel = MapLevel.CONTINENT)
        }
    }

    /** More airports than a search takes: the largest ones are in. */
    @Test
    fun mapWholeEurope() = paparazzi.snap {
        val europe = Regions.groups.getValue(RegionKind.CONTINENT).first { it.name == "Europa" }
        val largest = PlacesChoice(listOf(europe), listOf("POZ"), MAX_ORIGINS).airports
        Surface {
            PlacesContent(RouteEnd.FROM, largest, {}, {}, startMode = PlacesMode.MAP, startLevel = MapLevel.CONTINENT)
        }
    }

    @Test
    fun mapClustersDark() = paparazzi.snap(dark = true) {
        val far = listOf("LIS", "HEL", "TFS", "POZ")
        Surface { PlacesContent(RouteEnd.TO, far, {}, {}, startMode = PlacesMode.MAP, startLevel = MapLevel.AIRPORT) }
    }

    @Test
    fun mapFrom() = paparazzi.snap { PlacesOnMap(RouteEnd.FROM, defaults.homeAirports) }

    @Test
    fun formWithDifferentWeatherDark() = paparazzi.snap(dark = true) {
        val states = Regions.find("stany").first().airports
        val weather = Climate.typical(states, listOf(1, 2, 3))
        HomeContent(form.copy(query = SearchQuery(destinations = states), weatherTo = weather), SearchActions())
    }

    @Test
    fun formWithRegions() = paparazzi.snap {
        HomeContent(
            form.copy(
                query = SearchQuery(destinations = greeceAndMalta),
                weatherTo = listOf(TypicalWeather(Weather(Sky.SUN, 14, 22))),
            ),
            SearchActions(),
        )
    }
}
