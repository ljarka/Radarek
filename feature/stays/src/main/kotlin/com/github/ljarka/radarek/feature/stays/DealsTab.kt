package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.PlacesDialog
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
    val pins = remember(deals) { deals.pins() }
    // Where the small map was tapped; the big one starts there.
    var big by rememberSaveable { mutableStateOf<DoubleArray?>(null) }
    Column {
        PolandMap(
            areas.withDeals,
            stringResource(R.string.stays_map),
            Modifier.fillMaxWidth().height(MapHeight),
            pins = pins,
            onTapAt = { big = doubleArrayOf(it.lat, it.lon) },
        )
        Muted(
            stringResource(if (pins.isEmpty()) R.string.stays_map_tap else R.string.stays_map_caption),
            Modifier.padding(horizontal = Dimens.SpaceM, vertical = CardGap),
        )
    }
    big?.let { (lat, lon) ->
        PlacesDialog({ big = null }) { BigDealsMap(pins, GeoPoint(lat, lon), { big = null }, onOpenArea) }
    }
}

/** The same regions on the whole screen, to look closer and to choose one with a finger. */
@Composable
internal fun BigDealsMap(pins: List<AreaPin>, startAt: GeoPoint?, onClose: () -> Unit, onOpenArea: (String) -> Unit) =
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val areas = rememberStayAreas()
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClose) { Icon(Icons.Filled.Close, stringResource(CoreR.string.close)) }
                Text(stringResource(R.string.stays_big_map), style = MaterialTheme.typography.titleLarge)
            }
            PolandMap(
                areas.withDeals,
                stringResource(R.string.stays_map),
                Modifier.fillMaxWidth().weight(1f),
                pins = pins,
                zoomable = true,
                startAt = startAt,
                towns = remember(areas) { areas.of(StayAreaKind.CITY) },
            ) { onOpenArea(it.id) }
            Muted(stringResource(R.string.stays_big_map_hint), Modifier.padding(Dimens.SpaceM))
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
