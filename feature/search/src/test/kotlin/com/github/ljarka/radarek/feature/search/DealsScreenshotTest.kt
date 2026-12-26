package com.github.ljarka.radarek.feature.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import com.github.ljarka.radarek.core.data.DealsAnswer
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.Deal
import com.github.ljarka.radarek.core.model.DealReason
import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import com.github.ljarka.radarek.core.ui.component.BarItem
import com.github.ljarka.radarek.core.ui.component.FloatingTabBar
import com.github.ljarka.radarek.core.ui.component.FloatingTabBarSpace
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.OfflineStrip
import com.github.ljarka.radarek.core.ui.component.OfflineStripSpace
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class DealsScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val at = Instant.parse("2026-12-25T18:40:00Z")

    private fun offer(origin: String, destination: String, depart: String, days: Long, price: Double) = FlightOffer(
        sourceId = "ryanair",
        airline = "FR",
        origin = origin,
        destination = destination,
        departDate = LocalDate.parse(depart),
        returnDate = LocalDate.parse(depart).plusDays(days),
        price = price,
        bookingUrl = "https://example.com",
        fetchedAt = at,
    )

    private val bergamo = offer("POZ", "BGY", "2027-01-17", 7, 132.0)
    private val malta = offer("BER", "MLA", "2027-02-03", 4, 251.0)
    private val alicante = offer("WMI", "ALC", "2027-01-30", 4, 198.0)
    private val report = DealsReport(
        checkedAt = at,
        origins = listOf("POZ", "WAW", "WMI", "BER"),
        destinations = 84,
        deals = listOf(
            Deal(bergamo, DealReason.BELOW_USUAL, 244.0, 21),
            Deal(malta, DealReason.LOWEST_YET, 289.0, 21),
            Deal(alicante, DealReason.AMONG_CHEAPEST, null, 2),
        ),
        cheapest = listOf(bergamo, alicante),
    )

    @Composable
    private fun Deals(answer: DealsAnswer) = HomeContent(SearchUiState(), SearchActions(), tab = HomeTab.DEALS) {
        DealsTab(DealsUiState(answer, setOf(malta.offerKey), report.origins), DealsActions())
    }

    @Test
    fun deals() = paparazzi.snap { Deals(DealsAnswer.Found(report)) }

    @Test
    fun dealsDark() = paparazzi.snap(dark = true) { Deals(DealsAnswer.Found(report)) }

    /** Together with the bar of the app, which floats over every tab. */
    @Test
    fun withBar() = paparazzi.snap {
        CompositionLocalProvider(LocalBottomBarSpace provides FloatingTabBarSpace) {
            Box {
                Deals(DealsAnswer.Found(report))
                val star = rememberVectorPainter(Icons.Filled.Star)
                val items = listOf("Home", "Zapisane", "Alerty", "Ustawienia").map { BarItem(it, star) }
                FloatingTabBar(items, selected = 0, onSelect = {}, Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    @Test
    fun nothingSpecial() = paparazzi.snap { Deals(DealsAnswer.Found(report.copy(deals = emptyList()))) }

    @Test
    fun noServerDark() = paparazzi.snap(dark = true) { Deals(DealsAnswer.NoServer) }

    /** The strip of the app over every tab. */
    @Test
    fun offline() = paparazzi.snap {
        CompositionLocalProvider(LocalBottomBarSpace provides FloatingTabBarSpace + OfflineStripSpace) {
            Box {
                Deals(DealsAnswer.Failed(BrokenConnection(ConnectionProblem.NO_INTERNET), report))
                OfflineStrip(Modifier.align(Alignment.BottomCenter).padding(bottom = FloatingTabBarSpace))
                val star = rememberVectorPainter(Icons.Filled.Star)
                val items = listOf("Home", "Zapisane", "Alerty", "Ustawienia").map { BarItem(it, star) }
                FloatingTabBar(items, selected = 0, onSelect = {}, Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    private val silent = BrokenConnection(ConnectionProblem.SERVER_SILENT, "Serwer nie odpowiedział na czas.")

    @Test
    fun noConnection() = paparazzi.snap { Deals(DealsAnswer.Failed(silent)) }

    @Test
    fun earlierDealsDark() = paparazzi.snap(dark = true) { Deals(DealsAnswer.Failed(silent, report)) }

    @Test
    fun starting() = paparazzi.snap { Deals(DealsAnswer.Found(DealsReport())) }
}
