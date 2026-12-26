package com.github.ljarka.radarek.feature.saved

import androidx.compose.runtime.Composable
import com.github.ljarka.radarek.core.data.ServerOutage
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class SavedScreenshotTest {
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
        price = 249.0,
        bookingUrl = "https://example.com",
        fetchedAt = at,
    )
    private val rule = WatchRule(
        id = 1,
        name = "Okazje dokądkolwiek",
        origins = listOf("POZ", "WAW", "WMI", "BER"),
        maxPricePln = 250.0,
        minDropVsMedianPct = 20,
        lastCheckedAt = at,
        lastStatus = RunStatus.OK,
    )
    private val state = SavedUiState(
        loading = false,
        offers = listOf(
            SavedItem(
                SavedOffer(1, offer, SavedStatus.MONITORED, "Urodziny Ani, wracamy w niedzielę", at),
                offer.copy(price = 189.0),
                200.0,
                DealRating.of(189.0, List(24) { 290.0 }, 10, daysSeen = 24),
            ),
        ),
        rules = listOf(
            RuleItem(rule, offer),
            RuleItem(rule.copy(id = 2, name = "Włochy w marcu", lastStatus = null, lastCheckedAt = null), null),
        ),
    )

    @Composable
    private fun Saved(tab: SavedTab, state: SavedUiState = this.state) = SavedContent(state, tab, {}, SavedActions())

    @Test
    fun offers() = paparazzi.snap { Saved(SavedTab.OFFERS) }

    @Test
    fun offersDark() = paparazzi.snap(dark = true) { Saved(SavedTab.OFFERS) }

    @Test
    fun rules() = paparazzi.snap { Saved(SavedTab.RULES) }

    @Test
    fun rulesDark() = paparazzi.snap(dark = true) { Saved(SavedTab.RULES) }

    @Test
    fun rulesWithoutServer() = paparazzi.snap {
        val outage = ServerOutage(BrokenConnection(ConnectionProblem.SERVER_SILENT), at.plusSeconds(21_600))
        val items = listOf(
            RuleItem(rule.copy(lastStatus = RunStatus.NETWORK_ERROR), offer),
            RuleItem(rule.copy(id = 2, name = "Włochy w marcu", lastStatus = RunStatus.EMPTY), null),
        )
        Saved(SavedTab.RULES, state.copy(rules = items, outage = outage))
    }

    @Test
    fun noRules() = paparazzi.snap { Saved(SavedTab.RULES, SavedUiState(loading = false)) }

    @Test
    fun noRulesDark() = paparazzi.snap(dark = true) { Saved(SavedTab.RULES, SavedUiState(loading = false)) }
}
