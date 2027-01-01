package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.map.AreaPin
import com.github.ljarka.radarek.core.ui.map.PolandMap
import com.github.ljarka.radarek.core.ui.map.StayAreaKind
import com.github.ljarka.radarek.core.ui.map.rememberStayAreas
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val MapHeight = 330.dp

/** What the server found by itself in the regions of Poland. */
@Composable
internal fun DealsTab(state: StaysUiState, links: StaysLinks, actions: StaysActions) {
    val covered = coveredBottom()
    val reply = state.reply ?: return LoadingState(Modifier.padding(bottom = covered))
    val deals = state.deals
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dimens.SpaceM, end = Dimens.SpaceM, bottom = covered + Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        if (reply is StayReply.Failed && deals != null) {
            item { ConnectionNotice(reply.broken, deals.checkedAt, asking = state.asking, onRetry = actions.onRetry) }
        }
        if (deals == null) {
            item { NoStays(reply, state.asking, actions.onRetry, links.onOpenSettings) }
        } else {
            found(state, deals, links, actions)
        }
    }
}

private fun LazyListScope.found(state: StaysUiState, deals: StayDeals, links: StaysLinks, actions: StaysActions) {
    if (deals.source.status.isFailure) item { SourceNotice(deals.source) }
    item(key = "map") { DealsMap(deals, links.onOpenArea) }
    if (deals.checkedAt == null) {
        item { Explained(R.string.stays_starting, R.string.stays_starting_hint) }
        return
    }
    if (deals.deals.isEmpty()) item { Explained(R.string.stays_no_deals, R.string.stays_no_deals_hint) }
    items(deals.deals, key = { "${it.id}|${it.checkIn}" }) { stay ->
        val party = stay.foundParty()
        StayCard(
            stay,
            state.watched.watches.has(stay, party),
            { actions.onToggleStay(stay) },
            { links.onOpenStay(stay.id, party) },
            withDates = true,
        )
    }
    if (deals.daysCollected < deals.daysNeeded) item { Learning(deals) }
    item {
        Text(
            pluralStringResource(
                R.plurals.stays_checked,
                deals.regions,
                deals.regions,
                momentText(checkNotNull(deals.checkedAt)),
                deals.source.name,
            ),
            Modifier.fillMaxWidth().padding(vertical = Dimens.SpaceS),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun DealsMap(deals: StayDeals, onOpenArea: (String) -> Unit) = SoftCard {
    val areas = rememberStayAreas()
    val regions = remember(areas) { areas.of(StayAreaKind.REGION) }
    val pins = remember(deals) { deals.pins() }
    Column {
        PolandMap(
            regions,
            stringResource(R.string.stays_map),
            Modifier.fillMaxWidth().height(MapHeight),
            pins = pins,
        ) { onOpenArea(it.id) }
        Muted(
            stringResource(if (pins.isEmpty()) R.string.stays_map_tap else R.string.stays_map_caption),
            Modifier.padding(horizontal = Dimens.SpaceM, vertical = CardGap),
        )
    }
}

/** The lowest price of every region; the region of the best deal stands out. */
internal fun StayDeals.pins(): List<AreaPin> {
    val best = deals.firstOrNull()?.area
    return weekends.groupBy { it.area }
        .mapNotNull { (area, weeks) -> weeks.mapNotNull { it.stay?.perNight }.minOrNull()?.let { area to it } }
        .sortedByDescending { it.first == best }
        .map { (area, price) -> AreaPin(area, priceText(price), strong = area == best) }
}

@Composable
private fun Learning(deals: StayDeals) = SoftCard {
    Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Text(stringResource(R.string.stays_learning), style = MaterialTheme.typography.titleLarge)
        Muted(stringResource(R.string.stays_learning_hint, deals.daysNeeded, deals.daysCollected, deals.daysNeeded))
    }
}
