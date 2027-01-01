package com.github.ljarka.radarek.feature.search

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.SelfHostedSearchRepository
import com.github.ljarka.radarek.core.domain.OfferSort
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.isFar
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.ConnectionCard
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.DealRatingRow
import com.github.ljarka.radarek.core.ui.component.GlassButton
import com.github.ljarka.radarek.core.ui.component.GlassPill
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.OfferRow
import com.github.ljarka.radarek.core.ui.component.RunStatusTag
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.sourcesText
import com.github.ljarka.radarek.core.ui.format.placesText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.map.ConnectionsMap
import com.github.ljarka.radarek.core.ui.map.Hop
import com.github.ljarka.radarek.core.ui.map.MapPin
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val HeroHeight = 320.dp
private val HeroButtons = 100.dp
private val HeroFade = 44.dp
private val HeroAround = 28.dp

/** More lines than this on the map say nothing. */
private const val DRAWN_DESTINATIONS = 8
private const val SHOWN_TRIPS = 2

/** Trips to one place, in the chosen order. */
internal class DestinationGroup(val trips: List<RatedOffer>) {
    val best: RatedOffer get() = trips.first()
    val destination: String get() = best.offer.destination
}

internal fun List<RatedOffer>.byDestination(): List<DestinationGroup> =
    groupBy { it.offer.destination }.values.map(::DestinationGroup)

/** What was found, by destination, under a map with the cheapest connections. */
@Composable
internal fun ResultsScreen(state: SearchUiState, actions: SearchActions, modifier: Modifier = Modifier) {
    val results = state.results
    val groups = results?.offers.orEmpty().byDestination()
    val name = routeSummary(state.query)
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalBottomBarSpace.current
    Box(modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottom + Dimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM - Dimens.SpaceXs),
        ) {
            item { Hero(state.query, groups) }
            if (state.testData) item { TestDataBanner(Side) }
            // Asked again after a broken connection, the earlier prices stay in place.
            if (state.searching && results == null) item { Searching(actions.onCancel) }
            if (results != null) results(state, results, groups, actions) { actions.onWatch(name) }
        }
        Row(
            Modifier.padding(WindowInsets.statusBars.asPaddingValues()).padding(Dimens.SpaceM, Dimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        ) {
            val back = rememberVectorPainter(Icons.AutoMirrored.Filled.ArrowBack)
            GlassButton(back, stringResource(R.string.search_edit), actions.onOpenForm)
            GlassPill(actions.onOpenForm, Modifier.weight(1f)) {
                Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (results != null) {
                val bell = rememberVectorPainter(Icons.Filled.Notifications)
                GlassButton(bell, stringResource(R.string.search_watch), { actions.onWatch(name) })
            }
        }
    }
}

private val Side = Modifier.padding(horizontal = Dimens.SpaceM)

@Composable
private fun Hero(query: SearchQuery, groups: List<DestinationGroup>) {
    val cheapest = groups.minByOrNull { it.best.offer.price }
    // The cheapest one first, so that its price is never hidden by another.
    val drawn = (listOfNotNull(cheapest) + groups.filter { it !== cheapest }).take(DRAWN_DESTINATIONS)
    Column {
        ConnectionsMap(
            hops = drawn.map { Hop(it.best.offer.origin, it.destination, strong = it === cheapest) },
            description = stringResource(R.string.search_map),
            modifier = Modifier.fillMaxWidth().height(HeroHeight),
            pins = drawn.map { MapPin(it.destination, priceText(it.best.offer.price), strong = it === cheapest) },
            airports = if (groups.isEmpty()) query.origins + query.destinations else emptyList(),
            named = if (groups.isEmpty()) emptySet() else query.origins.toSet(),
            around = HeroAround,
            top = HeroButtons,
            bottom = HeroFade,
            fadeTo = MaterialTheme.colorScheme.background,
        )
        if (cheapest != null) {
            Text(
                stringResource(R.string.search_from_price, priceText(cheapest.best.offer.price)),
                Modifier.padding(horizontal = Dimens.SpaceM + Dimens.SpaceXs),
                style = MaterialTheme.typography.headlineMedium,
            )
        }
    }
}

@Composable
internal fun routeSummary(query: SearchQuery): String {
    val to = if (query.anywhere) stringResource(CoreR.string.places_anywhere) else placesText(query.destinations)
    val from = when (query.origins.size) {
        1 -> Places.city(query.origins.single())
        else -> pluralStringResource(CoreR.plurals.places_airports, query.origins.size, query.origins.size)
    }
    return "$from, ${if (query.anywhere) to.replaceFirstChar(Char::lowercase) else to}"
}

@Composable
private fun Searching(onCancel: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(Dimens.SpaceXl, Dimens.SpaceM),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.search_running), style = MaterialTheme.typography.titleLarge)
        Text(
            stringResource(R.string.search_running_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onCancel) { Text(stringResource(CoreR.string.cancel)) }
    }
}

private fun LazyListScope.results(
    state: SearchUiState,
    results: SearchResults,
    groups: List<DestinationGroup>,
    actions: SearchActions,
    onWatch: () -> Unit,
) {
    val problems = results.runs.filter { it.status.isFailure }
    val broken = results.broken
    if (broken != null) item { Broken(broken, results, state.searching, actions.onSearch) }
    if (groups.isNotEmpty()) item { SortChips(state.sort, actions.onSort) }
    if (problems.isNotEmpty() && results.runs.none { it.sourceId == SelfHostedSearchRepository.SERVER.id }) {
        item { SourceProblems(problems, state.sourceNames, Side) }
    }
    if (groups.isEmpty() && broken == null) item { NoOffers(state.query, results.runs, actions) }
    items(groups, key = { it.destination }) { group -> GroupCard(group, state, actions, Side) }
    item { NextSteps(state.testData, onWatch, actions.onCheckAirlines) }
}

@Composable
private fun SourceProblems(runs: List<SourceRun>, names: Map<String, String>, modifier: Modifier) {
    SectionCard(stringResource(R.string.search_problems), modifier) {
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
private fun Broken(broken: BrokenConnection, results: SearchResults, asking: Boolean, onRetry: () -> Unit) {
    val newest = results.offers.maxOfOrNull { it.offer.fetchedAt }
    if (newest == null) {
        ConnectionCard(broken, Side, asking, onRetry = onRetry)
    } else {
        ConnectionNotice(broken, newest, Side, asking = asking, onRetry = onRetry)
    }
}

/** The sources answered, and there is nothing. */
@Composable
private fun NoOffers(query: SearchQuery, runs: List<SourceRun>, actions: SearchActions) {
    val searching = runs.any { it.status == RunStatus.STILL_SEARCHING }
    val far = query.isFar && runs.none { it.sourceId == SourceIds.AVIASALES }
    val title = when {
        searching -> R.string.search_still
        query.activeFilters() > 0 -> R.string.search_nothing
        else -> R.string.search_nothing_plain
    }
    val hint = when {
        searching -> R.string.search_nothing_yet
        far -> R.string.search_nothing_far
        else -> R.string.search_nothing_hint
    }
    Column(
        Modifier.fillMaxWidth().padding(Dimens.SpaceXl, Dimens.SpaceM),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(
            stringResource(hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (searching) {
            // Nothing is known about the flights yet, so the filters are not to blame.
            TextButton(actions.onSearch) { Text(stringResource(R.string.deals_retry)) }
        } else {
            if (query.activeFilters() > 0) {
                TextButton(actions.onSearchWithoutFilters) { Text(stringResource(R.string.search_without_filters)) }
            }
            if (query.directOnly && !far) {
                TextButton(actions.onSearchWithChanges) { Text(stringResource(R.string.search_with_changes)) }
            }
        }
    }
}

@Composable
private fun SortChips(sort: OfferSort, onSort: (OfferSort) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.SpaceM),
    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
) {
    OfferSort.entries.forEach { option ->
        val label = when (option) {
            OfferSort.BASE_PRICE -> R.string.sort_base
            OfferSort.TOTAL_PRICE -> R.string.sort_total
            OfferSort.BIGGEST_DROP -> R.string.sort_drop
        }
        ToggleChip(stringResource(label), option == sort) { onSort(option) }
    }
}

@Composable
private fun GroupCard(group: DestinationGroup, state: SearchUiState, actions: SearchActions, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val best = group.best.offer
    val withBaggage = state.sort == OfferSort.TOTAL_PRICE
    SoftCard(modifier.animateContentSize()) {
        Column(
            Modifier.padding(start = Dimens.SpaceM, top = Dimens.SpaceS, end = Dimens.SpaceXs, bottom = Dimens.SpaceS),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GroupTitle(group, Modifier.weight(1f))
                IconButton(onClick = { actions.onOpenRoute(best.origin, best.destination) }) {
                    Icon(
                        painterResource(CoreR.drawable.ic_chart),
                        stringResource(R.string.search_route_history, Places.city(best.destination)),
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            DealRatingRow(group.best.rating, Modifier.padding(end = Dimens.SpaceM, bottom = Dimens.SpaceXs))
            group.trips.take(if (open) Int.MAX_VALUE else SHOWN_TRIPS).forEach { rated ->
                OfferRow(
                    offer = rated.offer,
                    pricePln = if (withBaggage) rated.totalPrice else rated.offer.price,
                    priceNote = if (withBaggage) stringResource(R.string.search_with_baggage) else null,
                    starred = rated.offer.offerKey in state.savedKeys,
                    onToggleStar = { actions.onToggleSaved(rated.offer) },
                    onClick = { actions.onOpenOffer(rated.offer) },
                )
            }
            if (state.query.passengers > 1) PassengersTotal(group.best, state.query.passengers)
            GroupFooter(group, open) { open = !open }
        }
    }
}

@Composable
private fun GroupTitle(group: DestinationGroup, modifier: Modifier) {
    val city = Places.city(group.destination)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Text(city, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge)
        Regions.countryOf(group.destination)?.takeIf { it != city }?.let {
            Text(
                it,
                Modifier.alignByBaseline(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun PassengersTotal(rated: RatedOffer, passengers: Int) = Text(
    stringResource(R.string.search_total_for, passengers, priceText(rated.totalPrice * passengers)),
    style = MaterialTheme.typography.bodySmall,
)

/** Where the prices come from, and the rest of the dates. */
@Composable
private fun GroupFooter(group: DestinationGroup, open: Boolean, onToggle: () -> Unit) = Row(
    Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
) {
    Text(
        sourcesText(group.trips.map { it.offer }),
        Modifier.weight(1f).padding(vertical = Dimens.SpaceS),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    val more = group.trips.size - SHOWN_TRIPS
    if (more > 0) {
        TextButton(onToggle) {
            Text(
                if (open) {
                    stringResource(R.string.search_fewer_dates)
                } else {
                    pluralStringResource(R.plurals.search_more_dates, more, more)
                },
            )
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, contentDescription = null)
        }
    }
}

@Composable
private fun NextSteps(testData: Boolean, onWatch: () -> Unit, onCheckAirlines: () -> Unit) = Row(
    Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
) {
    Button(onWatch, Modifier.weight(1f)) {
        Text(stringResource(R.string.search_watch), textAlign = TextAlign.Center)
    }
    // Prices typed in from a real page would mix with the invented ones.
    if (!testData) {
        OutlinedButton(onCheckAirlines, Modifier.weight(1f)) {
            Text(stringResource(R.string.search_check_airlines), textAlign = TextAlign.Center)
        }
    }
}
