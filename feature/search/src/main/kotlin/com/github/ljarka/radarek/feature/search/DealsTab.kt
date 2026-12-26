package com.github.ljarka.radarek.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.DealsAnswer
import com.github.ljarka.radarek.core.domain.dropVsMedianPct
import com.github.ljarka.radarek.core.model.Deal
import com.github.ljarka.radarek.core.model.DealReason
import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.component.ConnectionCard
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.DateTile
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.StarButton
import com.github.ljarka.radarek.core.ui.component.fromText
import com.github.ljarka.radarek.core.ui.component.sourcesText
import com.github.ljarka.radarek.core.ui.format.daysText
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.map.ConnectionsMap
import com.github.ljarka.radarek.core.ui.map.hops
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlin.math.roundToInt

private val FirstDealHeight = 268.dp
private val FirstDealText = 104.dp
private val EmptyMapHeight = 220.dp

class DealsActions(
    val onOpenRoute: (FlightOffer) -> Unit = {},
    val onToggleSaved: (FlightOffer) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/** Exceptionally cheap trips that the server found by itself. */
@Composable
fun DealsTab(state: DealsUiState, actions: DealsActions, modifier: Modifier = Modifier) {
    val covered =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalBottomBarSpace.current
    val answer = state.answer ?: return LoadingState(modifier.padding(bottom = covered))
    var showCheapest by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dimens.SpaceM, end = Dimens.SpaceM, bottom = covered + Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM - Dimens.SpaceXs),
    ) {
        when (answer) {
            DealsAnswer.NoServer -> item {
                NoDeals(state, R.string.deals_no_server, stringResource(R.string.deals_no_server_hint)) {
                    Button(actions.onOpenSettings) { Text(stringResource(R.string.deals_connect)) }
                }
            }

            DealsAnswer.OldServer -> item {
                NoDeals(state, R.string.deals_old_server, stringResource(R.string.deals_old_server_hint)) {
                    Retry(actions)
                }
            }

            is DealsAnswer.Failed -> {
                val last = answer.last
                if (last == null) {
                    item { ConnectionCard(answer.broken, asking = state.asking, onRetry = actions.onRetry) }
                } else {
                    item {
                        ConnectionNotice(
                            answer.broken,
                            last.checkedAt,
                            asking = state.asking,
                            onRetry = actions.onRetry,
                        )
                    }
                    found(state, last, showCheapest, { showCheapest = true }, actions)
                }
            }

            is DealsAnswer.Found -> found(state, answer.report, showCheapest, { showCheapest = true }, actions)
        }
    }
}

@Composable
private fun Retry(actions: DealsActions) = Button(actions.onRetry) { Text(stringResource(R.string.deals_retry)) }

private fun LazyListScope.found(
    state: DealsUiState,
    report: DealsReport,
    showCheapest: Boolean,
    onShowCheapest: () -> Unit,
    actions: DealsActions,
) {
    val checkedAt = report.checkedAt
    if (checkedAt == null) {
        item {
            NoDeals(state, R.string.deals_starting, stringResource(R.string.deals_starting_hint)) { Retry(actions) }
        }
        return
    }
    if (report.deals.isEmpty()) {
        item {
            NoDeals(state, R.string.deals_none, stringResource(R.string.deals_none_hint)) {
                if (!showCheapest && report.cheapest.isNotEmpty()) {
                    Button(onShowCheapest) { Text(stringResource(R.string.deals_show_cheapest)) }
                }
            }
        }
        if (showCheapest) {
            items(report.cheapest, key = {
                it.offerKey
            }) { DealCard(it, null, it.offerKey in state.savedKeys, actions) }
        }
    } else {
        val first = report.deals.first()
        item(key = "first") { FirstDeal(first, first.offer.offerKey in state.savedKeys, actions) }
        items(report.deals.drop(1), key = { it.offer.offerKey }) { deal ->
            DealCard(deal.offer, deal, deal.offer.offerKey in state.savedKeys, actions)
        }
    }
    item {
        Text(
            pluralStringResource(
                R.plurals.deals_checked,
                report.destinations,
                report.destinations,
                momentText(checkedAt),
            ),
            Modifier.fillMaxWidth().padding(vertical = Dimens.SpaceS),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** The best deal gets its connection on a map. */
@Composable
private fun FirstDeal(deal: Deal, starred: Boolean, actions: DealsActions) {
    val offer = deal.offer
    SoftCard(onClick = { actions.onOpenRoute(offer) }) {
        Column {
            Box(Modifier.height(FirstDealHeight)) {
                ConnectionsMap(
                    offer.hops(),
                    stringResource(R.string.search_map),
                    Modifier.fillMaxSize(),
                    named = setOf(offer.origin),
                    bottom = FirstDealText,
                    fadeTo = MaterialTheme.colorScheme.surfaceContainerLow,
                )
                Box(Modifier.align(Alignment.TopEnd).padding(Dimens.SpaceXs)) {
                    StarButton(starred, { actions.onToggleSaved(offer) })
                }
                Row(
                    Modifier.align(Alignment.BottomStart).padding(Dimens.SpaceM),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DateTile(offer.departDate, offer.returnDate)
                    Column(Modifier.weight(1f)) {
                        Text(Places.city(offer.destination), style = MaterialTheme.typography.headlineSmall)
                        Muted(fromText(offer))
                    }
                    Text(
                        priceText(offer.price),
                        style = MaterialTheme.typography.headlineSmall,
                        fontFamily = FontFamily.Default,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Column(Modifier.padding(start = Dimens.SpaceM, end = Dimens.SpaceM, bottom = Dimens.SpaceM)) {
                Reason(deal)
                Text(
                    sourcesText(listOf(offer)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun DealCard(offer: FlightOffer, deal: Deal?, starred: Boolean, actions: DealsActions) {
    SoftCard(onClick = { actions.onOpenRoute(offer) }) {
        Column(Modifier.padding(start = Dimens.SpaceM, top = 10.dp, end = Dimens.SpaceXs, bottom = 12.dp)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(13.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DateTile(offer.departDate, offer.returnDate)
                Column(Modifier.weight(1f)) {
                    Text(Places.city(offer.destination), style = MaterialTheme.typography.titleLarge)
                    Muted(fromText(offer))
                }
                Text(
                    priceText(offer.price),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                StarButton(starred, { actions.onToggleSaved(offer) })
            }
            if (deal != null) Reason(deal, Modifier.padding(top = Dimens.SpaceXs))
            Text(
                sourcesText(listOf(offer)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Reason(deal: Deal, modifier: Modifier = Modifier) {
    val sure = deal.reason != DealReason.AMONG_CHEAPEST
    val drop = deal.usualPrice?.let { dropVsMedianPct(deal.offer.price, it).roundToInt() } ?: 0
    val days = daysText(deal.daysSeen)
    Text(
        when (deal.reason) {
            DealReason.BELOW_USUAL -> stringResource(R.string.deal_below_usual, drop, days)
            DealReason.LOWEST_YET -> stringResource(R.string.deal_lowest_yet, days, drop)
            DealReason.AMONG_CHEAPEST -> stringResource(R.string.deal_among_cheapest)
        },
        modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = if (sure) FontWeight.Medium else FontWeight.Normal,
        color = if (sure) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Muted(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun NoDeals(state: DealsUiState, title: Int, hint: String, action: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        ConnectionsMap(
            hops = emptyList(),
            description = stringResource(R.string.search_map),
            modifier = Modifier.fillMaxWidth().height(EmptyMapHeight).clip(MaterialTheme.shapes.large),
            airports = state.homeAirports,
            named = emptySet(),
            around = EmptyMapHeight / 4,
            fadeTo = MaterialTheme.colorScheme.background,
        )
        Text(
            stringResource(title),
            Modifier.padding(start = Dimens.SpaceS, top = Dimens.SpaceS),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            hint,
            Modifier.padding(horizontal = Dimens.SpaceS).padding(bottom = Dimens.SpaceS),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.padding(horizontal = Dimens.SpaceS)) { action() }
    }
}
