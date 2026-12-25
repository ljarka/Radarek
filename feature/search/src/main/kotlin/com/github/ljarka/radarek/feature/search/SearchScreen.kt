package com.github.ljarka.radarek.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.domain.OfferSort
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SearchPreset
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.OfferCard
import com.github.ljarka.radarek.core.ui.component.RunStatusTag
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens

/** Everything the user can do on the search screen. */
class SearchActions(
    val onQuery: (SearchQuery) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onOpenForm: () -> Unit = {},
    val onSort: (OfferSort) -> Unit = {},
    val onOpenOffer: (FlightOffer) -> Unit = {},
    val onOpenAirline: (FlightOffer) -> Unit = {},
    val onToggleSaved: (FlightOffer) -> Unit = {},
    val onWatch: (String) -> Unit = {},
    val onCheckAirlines: () -> Unit = {},
    val onSavePreset: (String) -> Unit = {},
    val onRemovePreset: (SearchPreset) -> Unit = {},
    val onSaveGroup: (String) -> Unit = {},
)

private enum class NameDialog { PRESET, GROUP }

@Composable
fun SearchScreen(
    onOpenOffer: (String) -> Unit,
    onEditRule: (Long) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var checking by rememberSaveable { mutableStateOf(false) }
    SearchContent(
        state,
        SearchActions(
            onQuery = viewModel::setQuery,
            onSearch = viewModel::search,
            onCancel = viewModel::cancel,
            onOpenForm = viewModel::openForm,
            onSort = viewModel::setSort,
            onOpenOffer = { onOpenOffer(it.offerKey) },
            onOpenAirline = { context.openAirlinePage(it.bookingUrl) },
            onToggleSaved = viewModel::toggleSaved,
            onWatch = { viewModel.watch(it, onEditRule) },
            onCheckAirlines = { checking = true },
            onSavePreset = viewModel::savePreset,
            onRemovePreset = viewModel::removePreset,
            onSaveGroup = viewModel::saveGroup,
        ),
    )
    if (checking) {
        AirlineCheckSheet(
            query = state.query,
            linksFor = viewModel::airlineLinks,
            onOpen = { context.openAirlinePage(it.url) },
            onSavePrice = { trip, link, airline, price ->
                viewModel.recordPrice(trip, link, airline, price) { offerKey ->
                    checking = false
                    onOpenOffer(offerKey)
                }
            },
            onDismiss = { checking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchContent(state: SearchUiState, actions: SearchActions, modifier: Modifier = Modifier) {
    var dialog by rememberSaveable { mutableStateOf<NameDialog?>(null) }
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.search_title)) }) },
        bottomBar = { if (state.formOpen) SearchButton(state.canSearch, actions.onSearch) },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(Dimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
        ) {
            if (state.testData) item { TestDataBanner() }
            if (state.formOpen) {
                item { Presets(state.presets, actions, onSave = { dialog = NameDialog.PRESET }) }
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM)) {
                        RouteSection(state, actions.onQuery, onSaveGroup = { dialog = NameDialog.GROUP })
                        DatesSection(state.query, actions.onQuery)
                        FiltersSection(state.query, actions.onQuery)
                    }
                }
            } else {
                item { QuerySummary(state.query, actions.onOpenForm) }
                if (state.searching) item { Searching(actions.onCancel) }
                state.results?.let { results(state, it, actions) }
            }
        }
    }
    dialog?.let { kind ->
        NameDialog(
            title = stringResource(
                if (kind ==
                    NameDialog.PRESET
                ) {
                    R.string.search_preset_name
                } else {
                    R.string.search_group_name
                },
            ),
            onConfirm = {
                if (kind == NameDialog.PRESET) actions.onSavePreset(it) else actions.onSaveGroup(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
    }
}

@Composable
private fun SearchButton(enabled: Boolean, onSearch: () -> Unit) {
    Button(
        onClick = onSearch,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
        contentPadding = PaddingValues(Dimens.SpaceM),
    ) {
        Icon(Icons.Filled.Search, contentDescription = null)
        Text(" " + stringResource(R.string.search_button), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Presets(presets: List<SearchPreset>, actions: SearchActions, onSave: () -> Unit) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(presets, key = { it.name }) { preset ->
            InputChip(
                selected = false,
                onClick = { actions.onQuery(preset.query) },
                label = { Text(preset.name) },
                trailingIcon = {
                    IconButton(onClick = { actions.onRemovePreset(preset) }, Modifier.size(Dimens.SpaceL)) {
                        Icon(Icons.Filled.Close, stringResource(R.string.search_remove_preset, preset.name))
                    }
                },
            )
        }
        item { TextButton(onClick = onSave) { Text(stringResource(R.string.search_save_preset)) } }
    }
}

@Composable
private fun QuerySummary(query: SearchQuery, onEdit: () -> Unit) {
    SectionCard(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(routeSummary(query), style = MaterialTheme.typography.titleMedium)
                Text(
                    datesSummary(query),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = onEdit) { Text(stringResource(R.string.search_edit)) }
        }
    }
}

@Composable
private fun routeSummary(query: SearchQuery): String {
    val to = when {
        query.anywhere -> stringResource(R.string.search_anywhere)

        query.destinations.size > MAX_LISTED -> pluralStringResource(
            R.plurals.search_airports,
            query.destinations.size,
            query.destinations.size,
        )

        else -> query.destinations.joinToString("/", transform = Places::city)
    }
    return "${query.origins.joinToString("/")} → $to"
}

@Composable
private fun datesSummary(query: SearchQuery): String {
    val depart = query.exactDepart
    return if (depart != null) {
        datesText(depart, query.exactReturn)
    } else {
        pluralStringResource(R.plurals.search_months, query.monthsAhead, query.monthsAhead) + ", " +
            stringResource(R.string.search_trip_days, query.minTripDays, query.maxTripDays).lowercase()
    }
}

@Composable
private fun Searching(onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = Dimens.SpaceXl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.search_running), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(R.string.search_running_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onCancel) { Text(stringResource(CoreR.string.cancel)) }
    }
}

private fun LazyListScope.results(state: SearchUiState, results: SearchResults, actions: SearchActions) {
    val problems = results.runs.filter { it.status.isFailure }
    if (problems.isNotEmpty()) item { SourceProblems(problems, state.sourceNames) }
    if (results.offers.isEmpty()) {
        item { NoOffers(failed = problems.isNotEmpty()) }
    } else {
        item { ResultsHeader(results.offers.size, state.sort, actions.onSort) }
    }
    item { NextSteps(state.query, actions) }
    items(results.offers, key = { it.offer.offerKey }) { rated -> ResultCard(rated, state, actions) }
}

@Composable
private fun SourceProblems(runs: List<SourceRun>, names: Map<String, String>) {
    SectionCard(stringResource(R.string.search_problems)) {
        runs.forEach { run ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(names[run.sourceId] ?: run.sourceId, Modifier.weight(1f))
                RunStatusTag(run.status)
            }
            run.errorMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NoOffers(failed: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(vertical = Dimens.SpaceL),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.search_nothing), style = MaterialTheme.typography.titleMedium)
        Text(
            stringResource(if (failed) R.string.search_nothing_failed else R.string.search_nothing_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ResultsHeader(count: Int, sort: OfferSort, onSort: (OfferSort) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Text(pluralStringResource(R.plurals.search_found, count, count), style = MaterialTheme.typography.titleMedium)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            items(OfferSort.entries) { option ->
                val label = when (option) {
                    OfferSort.BASE_PRICE -> R.string.sort_base
                    OfferSort.TOTAL_PRICE -> R.string.sort_total
                    OfferSort.BIGGEST_DROP -> R.string.sort_drop
                }
                ToggleChip(stringResource(label), option == sort) { onSort(option) }
            }
        }
    }
}

@Composable
private fun NextSteps(query: SearchQuery, actions: SearchActions) {
    val name = routeSummary(query)
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Button(onClick = { actions.onWatch(name) }, Modifier.weight(1f)) {
            Text(stringResource(R.string.search_watch), textAlign = TextAlign.Center)
        }
        OutlinedButton(onClick = actions.onCheckAirlines, Modifier.weight(1f)) {
            Text(stringResource(R.string.search_check_airlines), textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun ResultCard(rated: RatedOffer, state: SearchUiState, actions: SearchActions) {
    val offer = rated.offer
    val saved = offer.offerKey in state.savedKeys
    OfferCard(
        offer = offer,
        baggagePln = rated.baggagePln,
        dropPct = rated.dropPct,
        onClick = { actions.onOpenOffer(offer) },
        footer = {
            if (state.query.passengers > 1) {
                Text(
                    stringResource(
                        R.string.search_total_for,
                        state.query.passengers,
                        priceText(rated.totalPrice * state.query.passengers),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        actions = {
            TextButton(onClick = {
                actions.onOpenAirline(offer)
            }) { Text(stringResource(R.string.search_open_airline)) }
            TextButton(onClick = { actions.onOpenOffer(offer) }) { Text(stringResource(R.string.search_history)) }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { actions.onToggleSaved(offer) }) {
                    Icon(
                        if (saved) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        stringResource(if (saved) R.string.search_unsave else R.string.search_save),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        },
    )
}

@Composable
private fun NameDialog(title: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(name, {
                name = it
            }, label = { Text(stringResource(R.string.search_name)) }, singleLine = true)
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.search_save_name))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) } },
    )
}

private const val MAX_LISTED = 3
