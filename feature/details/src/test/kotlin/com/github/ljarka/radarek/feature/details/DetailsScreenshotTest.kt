package com.github.ljarka.radarek.feature.details

import com.github.ljarka.radarek.core.data.RuleHistory
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.domain.PriceStats
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.testing.TallScreen
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class DetailsScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val at = Instant.parse("2026-12-25T12:00:00Z")
    private val offer = FlightOffer(
        sourceId = "ryanair",
        airline = "FR",
        origin = "POZ",
        destination = "BCN",
        departDate = LocalDate.parse("2027-01-14"),
        returnDate = LocalDate.parse("2027-01-17"),
        price = 189.0,
        bookingUrl = "https://example.com",
        fetchedAt = at,
    )
    private val prices = listOf(310.0, 295.0, 299.0, 340.0, 320.0, 280.0, 262.0, 289.0, 285.0, 240.0, 210.0, 189.0)
    private val points = prices.mapIndexed { index, price ->
        PricePoint(at - Duration.ofDays((prices.size - 1L - index) * 4), price)
    }
    private val stats = PriceStats.from(points, at)
    private val offerState = OfferDetailsUiState.Ready(
        offer = offer,
        baggagePln = 200.0,
        history = points,
        stats = stats,
        rating = DealRating.of(offer.price, prices, neededSamples = 10, daysSeen = 45),
        saved = SavedOffer(1, offer, SavedStatus.MONITORED, "Urodziny Ani", at, alertTargetPricePln = 200.0),
    )
    private val rule = WatchRule(
        id = 1,
        name = "Okazje dokądkolwiek",
        origins = listOf("POZ", "WAW", "WMI", "BER"),
        maxPricePln = 250.0,
        lastCheckedAt = at,
        lastStatus = RunStatus.OK,
    )
    private val ruleState = RuleDetailsUiState.Ready(
        rule = rule,
        history = RuleHistory(points, offer),
        stats = stats,
        cheapestBaggagePln = 200.0,
        testData = false,
        scanning = false,
    )
    private val editorState = RuleEditorUiState(rule, listOf("POZ", "WAW", "WMI", "BER"))

    @Test
    fun offer() = paparazzi.snap(device = TallScreen) { OfferDetailsContent(offerState, OfferDetailsActions()) }

    @Test
    fun offerDark() = paparazzi.snap(dark = true) { OfferDetailsContent(offerState, OfferDetailsActions()) }

    @Test
    fun rule() = paparazzi.snap(device = TallScreen) { RuleDetailsContent(ruleState, RuleDetailsActions()) }

    @Test
    fun ruleDark() = paparazzi.snap(dark = true) { RuleDetailsContent(ruleState, RuleDetailsActions()) }

    @Test
    fun editor() = paparazzi.snap(device = TallScreen) { RuleEditorContent(editorState, {}, {}, {}, {}) }

    @Test
    fun editorDark() = paparazzi.snap(dark = true) { RuleEditorContent(editorState, {}, {}, {}, {}) }

    private val route = RouteUiState(
        origin = "POZ",
        destination = "BGY",
        prices = RoutePrices(
            days = listOf(245, 239, 249, 262, 262, 248, 231, 236, 259, 274, 251, 246, 238, 229, 198, 171, 132)
                .mapIndexed { day, price ->
                    DayPrice(LocalDate.parse("2026-12-09").plusDays(day.toLong()), price + 0.0)
                },
            usualPrice = 246.0,
            trips = listOf("2027-01-17", "2027-01-24", "2027-01-29").map {
                offer.copy(
                    destination = "BGY",
                    departDate = LocalDate.parse(it),
                    returnDate = LocalDate.parse(it).plusDays(5),
                    price = 132.0,
                )
            },
        ),
    )

    @Test
    fun route() = paparazzi.snap { RouteContent(route, RouteActions()) }

    @Test
    fun routeDark() = paparazzi.snap(dark = true) { RouteContent(route, RouteActions()) }

    @Test
    fun youngRouteDark() = paparazzi.snap(dark = true) {
        val prices = route.prices!!
        RouteContent(
            route.copy(prices = prices.copy(days = prices.days.takeLast(3), usualPrice = null)),
            RouteActions(),
        )
    }

    @Test
    fun unknownRoute() = paparazzi.snap { RouteContent(route.copy(prices = RoutePrices()), RouteActions()) }
}
