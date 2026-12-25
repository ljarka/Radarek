package com.github.ljarka.radarek.feature.search

import com.github.ljarka.radarek.core.data.AppSettings
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.testing.TallScreen
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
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

    private fun rated(offer: FlightOffer, usual: Double, samples: Int) =
        RatedOffer(offer, 200.0, DealRating.of(offer.price, List(samples) { usual + it }, neededSamples = 10))

    private val barcelona = offer("POZ", "BCN", 189.0)
    private val malta = offer("BER", "MLA", 250.75).copy(originalPrice = 59.0, originalCurrency = "EUR")
    private val results = form.copy(
        formOpen = false,
        query = SearchQuery(),
        results = SearchResults(
            offers = listOf(
                rated(barcelona, usual = 290.0, samples = 24),
                rated(malta, usual = 285.0, samples = 6),
                rated(offer("WMI", "BGY", 329.0), usual = 260.0, samples = 30),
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
        ),
        sourceNames = mapOf("ryanair" to "Ryanair"),
    )

    @Test
    fun form() = paparazzi.snap(device = TallScreen) { SearchContent(form, SearchActions()) }

    @Test
    fun formDark() = paparazzi.snap(dark = true) { SearchContent(form, SearchActions()) }

    @Test
    fun results() = paparazzi.snap(device = TallScreen) { SearchContent(results, SearchActions()) }

    @Test
    fun resultsDark() = paparazzi.snap(dark = true) { SearchContent(results, SearchActions()) }

    @Test
    fun blockedSource() = paparazzi.snap { SearchContent(failed, SearchActions()) }

    @Test
    fun blockedSourceDark() = paparazzi.snap(dark = true) { SearchContent(failed, SearchActions()) }
}
