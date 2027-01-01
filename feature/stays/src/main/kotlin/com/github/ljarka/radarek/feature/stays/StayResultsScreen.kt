package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.domain.StaySort
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.GlassButton
import com.github.ljarka.radarek.core.ui.component.GlassPill
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.map.StayPin
import com.github.ljarka.radarek.core.ui.map.StaysMap
import com.github.ljarka.radarek.core.ui.map.rememberStayAreas
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val MapHeight = 300.dp
private val MapTop = 76.dp
private val MapFade = 32.dp

class StayResultsActions(
    val onBack: () -> Unit = {},
    val onOpenStay: (Stay) -> Unit = {},
    val onToggleStay: (Stay) -> Unit = {},
    val onSort: (StaySort) -> Unit = {},
    val onFilters: () -> Unit = {},
    val onWithoutFilters: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
internal fun StayResultsScreen(
    onBack: () -> Unit,
    onOpenStay: (String, StayParty) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: StayResultsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var filtering by rememberSaveable { mutableStateOf(false) }
    val party = state.query.party
    WithPhotos(viewModel.photos) {
        StayResultsContent(
            state,
            StayResultsActions(
                onBack = onBack,
                onOpenStay = { onOpenStay(it.id, party) },
                onToggleStay = { viewModel.watching.toggle(it, party) },
                onSort = viewModel::setSort,
                onFilters = { filtering = true },
                onWithoutFilters = { viewModel.setQuery(state.query.withoutFilters()) },
                onRetry = viewModel::refresh,
                onOpenSettings = onOpenSettings,
            ),
        )
    }
    if (filtering) {
        StayBottomSheet(StaySheet.FILTERS, state.query, party.checkIn, viewModel::setQuery) { filtering = false }
    }
}

/** What the search found for one date: on a map and as a list. */
@Composable
fun StayResultsContent(state: StayResultsUiState, actions: StayResultsActions, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
) {
    Box {
        LazyColumn(contentPadding = PaddingValues(bottom = coveredBottom() + Dimens.SpaceM)) {
            item(key = "map") { ResultsMap(state, actions.onOpenStay) }
            val reply = state.reply
            when {
                reply == null -> item { Searching(state.query) }

                state.found == null -> item {
                    Box(Modifier.padding(horizontal = Dimens.SpaceM)) {
                        NoStays(reply, asking = false, actions.onRetry, actions.onOpenSettings)
                    }
                }

                else -> found(state, actions)
            }
        }
        Row(
            Modifier.statusBarsPadding().padding(Dimens.SpaceM, Dimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            BackButton(actions.onBack)
            GlassPill(actions.onBack, Modifier.weight(1f)) {
                val party = state.query.party
                Text(
                    "${areasText(
                        state.query.areas,
                        rememberStayAreas(),
                    )}, ${rangeText(party)}, ${peopleText(party.people)}",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            GlassButton(
                painterResource(CoreR.drawable.ic_tune),
                stringResource(R.string.stays_filters),
                actions.onFilters,
            )
        }
    }
}

private fun LazyListScope.found(state: StayResultsUiState, actions: StayResultsActions) {
    val found = state.found ?: return
    val side = Modifier.padding(horizontal = Dimens.SpaceM).padding(bottom = CardGap)
    item { SourceNotice(found.source, side) }
    item { SourceNotice(found.instead, side, standIn = found.source) }
    if (found.stays.isEmpty()) {
        // An error of the source is already explained; only a real answer may say that nothing is free.
        if (found.error == null) {
            item { Box(side) { Explained(R.string.stays_none, R.string.stays_none_hint) } }
        } else {
            item { Box(side) { NoAnswer(actions) } }
        }
        return
    }
    if (state.shown.isEmpty()) {
        item {
            Column(side, verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
                val count = found.stays.size
                Explained(R.string.stays_filtered_out, R.string.stays_filtered_out_hint)
                Button(actions.onWithoutFilters, Modifier.padding(horizontal = Dimens.SpaceS)) {
                    Text(pluralStringResource(R.plurals.stays_show_all, count, count))
                }
            }
        }
        return
    }
    item { Sorting(state.sort, actions.onSort) }
    if (!found.source.history) {
        item {
            Muted(
                stringResource(R.string.stays_live_hint, found.source.name),
                side.padding(horizontal = Dimens.SpaceXs),
            )
        }
    }
    items(state.shown, key = { it.id }) { stay ->
        StayCard(
            stay,
            state.watches.has(stay, state.query.party),
            { actions.onToggleStay(stay) }.takeIf { found.source.history },
            { actions.onOpenStay(stay) },
            side,
        )
    }
    item {
        val count = state.shown.size
        val words = pluralStringResource(R.plurals.stays_count, count, count)
        val at = found.checkedAt?.let { stringResource(R.string.stays_prices_from, found.source.name, momentText(it)) }
        Muted(listOfNotNull(words, at).joinToString(" "), side.fillMaxWidth())
    }
}

@Composable
private fun NoAnswer(actions: StayResultsActions) = Explained(R.string.stays_no_answer, R.string.stays_no_answer_hint) {
    Button(actions.onRetry) { Text(stringResource(R.string.stays_retry)) }
}

@Composable
private fun ResultsMap(state: StayResultsUiState, onOpenStay: (Stay) -> Unit) {
    val areas = rememberStayAreas()
    val regions = remember(state.query.areas) { state.query.areas.mapNotNull { areas[it] } }
    val pins = remember(state.shown) {
        state.shown.mapIndexedNotNull { index, stay ->
            stay.perNight?.let { StayPin(stay.id, priceText(it), stay.at, strong = index == 0) }
        }
    }
    StaysMap(
        pins,
        regions,
        stringResource(R.string.stays_map_results),
        Modifier.fillMaxWidth().height(MapHeight),
        top = MapTop,
        bottom = MapFade,
        fadeTo = MaterialTheme.colorScheme.background,
    ) { id -> state.shown.find { it.id == id }?.let(onOpenStay) }
}

@Composable
private fun Searching(query: StayQuery) = Column(
    Modifier.padding(horizontal = Dimens.SpaceL, vertical = Dimens.SpaceM),
    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
) {
    val where = areasText(query.areas, rememberStayAreas())
    Text(stringResource(R.string.stays_searching, where), style = MaterialTheme.typography.headlineSmall)
    LinearProgressIndicator(Modifier.fillMaxWidth())
    Muted(stringResource(R.string.stays_searching_hint))
}

@Composable
private fun Sorting(chosen: StaySort, onSort: (StaySort) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceXs),
    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
    verticalAlignment = Alignment.CenterVertically,
) {
    StaySort.entries.forEach { sort ->
        val name = when (sort) {
            StaySort.DEAL -> R.string.stays_sort_deal
            StaySort.PRICE -> R.string.stays_sort_price
            StaySort.RATING -> R.string.stays_sort_rating
        }
        ToggleChip(stringResource(name), sort == chosen) { onSort(sort) }
    }
}
