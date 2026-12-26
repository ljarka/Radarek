package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.ljarka.radarek.core.data.RuleHistory
import com.github.ljarka.radarek.core.data.RuleSuggestion
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.LimitSuggestion
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.domain.PriceStats
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.Ticket
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.testing.TallScreen
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
    private val withChange = offer.copy(
        sourceId = "combined",
        destination = "TIA",
        departTime = LocalTime.of(6, 0),
        returnTime = LocalTime.of(20, 0),
        stops = 1,
        price = 170.0,
        foundOn = LocalDate.parse("2026-12-23"),
        tickets = listOf(
            ticket("FR", "POZ-BGY", "2027-01-14T06:00", "2027-01-14T08:00", 50.0),
            ticket("FR", "BGY-TIA", "2027-01-14T11:30", "2027-01-14T13:15", 40.0),
            ticket("W6", "TIA-POZ", "2027-01-17T20:00", null, 80.0)
                .copy(sourceId = "aviasales", foundOn = LocalDate.parse("2026-12-23")),
        ),
    )

    private fun ticket(airline: String, route: String, depart: String, arrive: String?, price: Double) = Ticket(
        sourceId = "ryanair",
        airline = airline,
        origin = route.substringBefore('-'),
        destination = route.substringAfter('-'),
        departAt = LocalDateTime.parse(depart),
        arriveAt = arrive?.let(LocalDateTime::parse),
        price = price,
        bookingUrl = "https://example.com",
    )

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

    private val changeState = offerState.copy(offer = withChange, baggagePln = 310.0, saved = null)

    @Test
    fun separateTickets() =
        paparazzi.snap(device = TallScreen) { OfferDetailsContent(changeState, OfferDetailsActions()) }

    @Test
    fun separateTicketsDark() = paparazzi.snap(dark = true) { OfferDetailsContent(changeState, OfferDetailsActions()) }

    @Test
    fun rule() = paparazzi.snap(device = TallScreen) { RuleDetailsContent(ruleState, RuleDetailsActions()) }

    @Test
    fun ruleDark() = paparazzi.snap(dark = true) { RuleDetailsContent(ruleState, RuleDetailsActions()) }

    @Test
    fun editor() = paparazzi.snap(device = TallScreen) { RuleEditorContent(editorState, RuleEditorActions()) }

    @Test
    fun editorDark() = paparazzi.snap(dark = true) { RuleEditorContent(editorState, RuleEditorActions()) }

    private val japan = WatchRule(
        name = "Japonia",
        origins = listOf("WAW", "BER"),
        destinations = listOf("NRT", "HND"),
        directOnly = false,
        maxPricePln = 2550.0,
    )
    private val tokyo = offer.copy(origin = "WAW", destination = "NRT", price = 2844.0)

    private val first = LimitSuggestion(2550.0, 1, 0, usual = null, lowest = 2844.0, cheapestNow = 2844.0)
    private val usual = LimitSuggestion(2620.0, 12, 3, usual = 3100.0, lowest = 2500.0, cheapestNow = 2844.0)

    /** The end of the editor alone: the price of the first days taken over, one next to the user's own, and none. */
    @Composable
    private fun Prices() = Column(Modifier.padding(Dimens.SpaceM), Arrangement.spacedBy(Dimens.SpaceM)) {
        val none = japan.copy(maxPricePln = 0.0)
        listOf(
            RuleEditorUiState(japan, suggestion = RuleSuggestion(first, tokyo)),
            RuleEditorUiState(japan.copy(maxPricePln = 400.0), suggestion = RuleSuggestion(usual, tokyo)),
            RuleEditorUiState(none, suggestion = RuleSuggestion(null, tokyo.copy(airline = "LH"))),
            RuleEditorUiState(none),
            RuleEditorUiState(none, check = PriceCheck.RUNNING),
            RuleEditorUiState(none, check = PriceCheck.NOTHING_FOUND),
        ).forEach { SectionCard("") { PriceLimit(it.rule ?: none, it, RuleEditorActions()) } }
    }

    @Test
    fun suggestedPrices() = paparazzi.snap(device = TallScreen) { Prices() }

    @Test
    fun suggestedPricesDark() = paparazzi.snap(dark = true, device = TallScreen) { Prices() }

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
    fun routeWithoutServer() = paparazzi.snap {
        RouteContent(route.copy(broken = BrokenConnection(ConnectionProblem.SERVER_SILENT)), RouteActions())
    }

    @Test
    fun unknownRoute() = paparazzi.snap { RouteContent(route.copy(prices = RoutePrices()), RouteActions()) }
}
