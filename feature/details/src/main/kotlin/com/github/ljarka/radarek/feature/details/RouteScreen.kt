package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.ui.component.ConnectionCard
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.GlassButton
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.OfferRow
import com.github.ljarka.radarek.core.ui.component.PillTabs
import com.github.ljarka.radarek.core.ui.component.PriceChart
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.sourcesText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.shortDayText
import com.github.ljarka.radarek.core.ui.map.ConnectionsMap
import com.github.ljarka.radarek.core.ui.map.Hop
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.LocalDate
import java.time.ZoneId

private val HeroHeight = 280.dp
private val HeroButtons = 64.dp
private val HeroFade = 44.dp

private enum class Period(val label: Int, val days: Long) {
    MONTH(R.string.route_month, 30),
    QUARTER(R.string.route_quarter, 90),
    YEAR(R.string.route_year, 365),
}

class RouteActions(
    val onBack: () -> Unit = {},
    val onOpenOffer: (FlightOffer) -> Unit = {},
    val onToggleSaved: (FlightOffer) -> Unit = {},
    val onRetry: () -> Unit = {},
)

@Composable
fun RouteScreen(onBack: () -> Unit, onOpenOffer: (String) -> Unit, viewModel: RouteViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RouteContent(
        state,
        RouteActions(onBack, {
            viewModel.open(it, onOpenOffer)
        }, viewModel::toggleSaved, viewModel::refresh),
    )
}

/** One route over time: how its lowest price moved from day to day, and the cheapest dates now. */
@Composable
fun RouteContent(state: RouteUiState, actions: RouteActions, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
) {
    val from = Places.city(state.origin)
    val to = Places.city(state.destination)
    val covered = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalBottomBarSpace.current
    Box {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = covered + Dimens.SpaceM)) {
            ConnectionsMap(
                listOf(Hop(state.origin, state.destination)),
                stringResource(R.string.route_map, from, to),
                Modifier.fillMaxWidth().height(HeroHeight),
                top = HeroButtons,
                bottom = HeroFade,
                fadeTo = MaterialTheme.colorScheme.background,
            )
            Column(
                Modifier.padding(horizontal = Dimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM - Dimens.SpaceXs),
            ) {
                Column(Modifier.padding(horizontal = Dimens.SpaceXs)) {
                    Text("$from – $to", style = MaterialTheme.typography.headlineMedium)
                    state.prices?.trips?.minOfOrNull { it.price }?.let {
                        Muted(stringResource(R.string.route_from_price, priceText(it)))
                    }
                }
                val prices = state.prices
                if (prices == null) {
                    LoadingState(Modifier.height(HeroHeight))
                } else {
                    val broken = state.broken
                    if (broken != null && prices.days.isEmpty() && prices.trips.isEmpty()) {
                        ConnectionCard(broken, asking = state.asking, onRetry = actions.onRetry)
                        return@Column
                    }
                    if (broken != null) {
                        val newest = prices.trips.maxOfOrNull { it.fetchedAt }
                        ConnectionNotice(broken, newest, asking = state.asking, onRetry = actions.onRetry)
                    }
                    History(prices)
                    if (prices.trips.isNotEmpty()) Trips(prices.trips, state.savedKeys, actions)
                }
            }
        }
        val back = rememberVectorPainter(Icons.AutoMirrored.Filled.ArrowBack)
        GlassButton(
            back,
            stringResource(R.string.details_back),
            actions.onBack,
            Modifier.statusBarsPadding().padding(Dimens.SpaceM, Dimens.SpaceS),
        )
    }
}

@Composable
private fun History(prices: RoutePrices) = SoftCard {
    var period by rememberSaveable { mutableStateOf(Period.MONTH) }
    val days = prices.days
    val last = days.lastOrNull()?.date
    val young = prices.usualPrice == null
    Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Text(stringResource(R.string.route_history), style = MaterialTheme.typography.titleLarge)
        if (last == null) {
            Muted(stringResource(R.string.route_no_history))
            return@Column
        }
        val since = shortDayText(days.first().date)
        Muted(
            if (young) {
                stringResource(R.string.route_young, since, DealRating.NEEDED_DAYS)
            } else {
                stringResource(R.string.route_explained)
            },
        )
        val shown = days.filter { it.date > last.minusDays(period.days) }
        PriceChart(
            shown.map { it.toPoint() },
            prices.usualPrice,
            threshold = null,
            // The empty part shows how much is still to be collected.
            until = days.first().date.plusDays(DealRating.NEEDED_DAYS.toLong()).takeIf { young }?.noon(),
        )
        // Choosing a period makes sense only when there is more than the shortest one.
        if (days.first().date <= last.minusDays(Period.MONTH.days)) {
            PillTabs(Period.entries.map { stringResource(it.label) }, period.ordinal, { period = Period.entries[it] })
        }
    }
}

private fun DayPrice.toPoint() = PricePoint(date.noon(), price)

private fun LocalDate.noon() = atTime(NOON, 0).atZone(ZoneId.systemDefault()).toInstant()

private const val NOON = 12

@Composable
private fun Trips(trips: List<FlightOffer>, savedKeys: Set<String>, actions: RouteActions) = SoftCard {
    Column(Modifier.padding(start = Dimens.SpaceM, top = Dimens.SpaceM, end = Dimens.SpaceXs, bottom = Dimens.SpaceM)) {
        Text(stringResource(R.string.route_trips), style = MaterialTheme.typography.titleLarge)
        trips.forEach { trip ->
            OfferRow(
                trip,
                trip.price,
                starred = trip.offerKey in savedKeys,
                onToggleStar = { actions.onToggleSaved(trip) },
                onClick = { actions.onOpenOffer(trip) },
            )
        }
        Muted(sourcesText(trips))
    }
}

@Composable
private fun Muted(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)
