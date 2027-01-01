package com.github.ljarka.radarek.feature.saved

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.ManualScan
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.MessageState
import com.github.ljarka.radarek.core.ui.component.OfferCard
import com.github.ljarka.radarek.core.ui.component.RunStatusTag
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.StarButton
import com.github.ljarka.radarek.core.ui.component.Tag
import com.github.ljarka.radarek.core.ui.component.TagTone
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlinx.coroutines.launch

enum class SavedTab { OFFERS, RULES }

class SavedActions(
    val onOpenOffer: (String) -> Unit = {},
    val onOpenAirline: (FlightOffer) -> Unit = {},
    val onRemove: (SavedOffer) -> Unit = {},
    val onOpenRule: (Long) -> Unit = {},
    val onNewRule: () -> Unit = {},
    val onWatchAnywhere: () -> Unit = {},
    val onEnabled: (WatchRule, Boolean) -> Unit = { _, _ -> },
    val onScan: () -> Unit = {},
)

/** What is watched among flights; `:app` shows it inside the screen of flights, which has the title. */
@Composable
fun SavedScreen(
    onOpenOffer: (String) -> Unit,
    onOpenRule: (Long) -> Unit,
    onNewRule: () -> Unit,
    viewModel: SavedViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removedText = stringResource(R.string.saved_removed)
    val undoText = stringResource(R.string.saved_undo)
    val anywhereName = stringResource(R.string.saved_anywhere_name)
    var tab by rememberSaveable { mutableStateOf(SavedTab.OFFERS) }
    SavedContent(
        state = state,
        tab = tab,
        onTab = { tab = it },
        actions = SavedActions(
            onOpenOffer = onOpenOffer,
            onOpenAirline = { context.openAirlinePage(it.bookingUrl) },
            onRemove = { offer ->
                viewModel.remove(offer)
                scope.launch {
                    val answer = snackbar.showSnackbar(removedText, undoText, duration = SnackbarDuration.Short)
                    if (answer == SnackbarResult.ActionPerformed) viewModel.restore(offer)
                }
            },
            onOpenRule = onOpenRule,
            onNewRule = onNewRule,
            onWatchAnywhere = { viewModel.watchAnywhere(anywhereName) },
            onEnabled = viewModel::setEnabled,
            onScan = viewModel::scanNow,
        ),
        snackbar = snackbar,
    )
}

@Composable
fun SavedContent(
    state: SavedUiState,
    tab: SavedTab,
    onTab: (SavedTab) -> Unit,
    actions: SavedActions,
    modifier: Modifier = Modifier,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val covered = LocalBottomBarSpace.current
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = covered)) },
        topBar = {
            Row(
                Modifier.padding(horizontal = Dimens.SpaceM),
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
            ) {
                ToggleChip(stringResource(R.string.saved_offers), tab == SavedTab.OFFERS) { onTab(SavedTab.OFFERS) }
                ToggleChip(stringResource(R.string.saved_rules), tab == SavedTab.RULES) { onTab(SavedTab.RULES) }
            }
        },
        floatingActionButton = {
            if (tab == SavedTab.RULES) {
                ExtendedFloatingActionButton(
                    modifier = Modifier.padding(bottom = covered),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    onClick = actions.onNewRule,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.saved_new_rule)) },
                )
            }
        },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when {
            state.loading -> LoadingState(content)

            tab == SavedTab.OFFERS && state.offers.isEmpty() ->
                MessageState(
                    stringResource(R.string.saved_no_offers),
                    content,
                    stringResource(R.string.saved_no_offers_hint),
                )

            tab == SavedTab.RULES && state.rules.isEmpty() ->
                MessageState(
                    stringResource(R.string.saved_no_rules),
                    content,
                    stringResource(R.string.saved_no_rules_hint),
                    stringResource(R.string.saved_watch_anywhere),
                    actions.onWatchAnywhere,
                )

            else -> LazyColumn(
                content,
                contentPadding = PaddingValues(
                    start = Dimens.SpaceM,
                    top = Dimens.SpaceS,
                    end = Dimens.SpaceM,
                    bottom = covered + Dimens.FabClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
            ) {
                if (state.testData) item { TestDataBanner() }
                if (tab == SavedTab.OFFERS) offers(state.offers, actions) else rules(state, actions)
            }
        }
    }
}

private fun LazyListScope.offers(offers: List<SavedItem>, actions: SavedActions) {
    items(offers, key = { it.saved.id }) { item ->
        OfferCard(
            offer = item.latest,
            baggagePln = item.baggagePln,
            rating = item.rating,
            onClick = { actions.onOpenOffer(item.latest.offerKey) },
            footer = {
                SinceSaved(item)
                if (item.saved.note.isNotBlank()) {
                    Text(
                        item.saved.note,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            },
            actions = {
                if (item.latest.returnBookingUrl == null) {
                    TextButton(onClick = {
                        actions.onOpenAirline(item.latest)
                    }) { Text(stringResource(R.string.saved_buy)) }
                }
                TextButton(onClick = {
                    actions.onOpenOffer(item.latest.offerKey)
                }) { Text(stringResource(R.string.saved_details)) }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    StarButton(starred = true, onToggle = { actions.onRemove(item.saved) })
                }
            },
        )
    }
}

@Composable
private fun SinceSaved(item: SavedItem) {
    val change = item.latest.price - item.saved.offer.price
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Tag(
            stringResource(
                when (item.saved.status) {
                    SavedStatus.CONSIDERING -> R.string.saved_considering
                    SavedStatus.MONITORED -> R.string.saved_monitored
                    SavedStatus.BOUGHT -> R.string.saved_bought
                    SavedStatus.REJECTED -> R.string.saved_rejected
                },
            ),
            if (item.saved.status == SavedStatus.BOUGHT) TagTone.GOOD else TagTone.NEUTRAL,
        )
        if (change <= -1) Tag(stringResource(R.string.saved_cheaper, priceText(-change)), TagTone.GOOD)
        if (change >= 1) Tag(stringResource(R.string.saved_dearer, priceText(change)), TagTone.WARNING)
    }
}

private fun LazyListScope.rules(state: SavedUiState, actions: SavedActions) {
    val outage = state.outage
    // While a check runs, its progress says more than the failure before it.
    if (outage != null && state.scan == null) {
        item { ConnectionNotice(outage.broken, earlier = null, failedAt = outage.at, onRetry = actions.onScan) }
    } else {
        item { ScanAll(state.scan, actions.onScan) }
    }
    items(state.rules, key = { it.rule.id }) { item -> RuleCard(item, actions) }
}

@Composable
private fun ScanAll(scan: ManualScan?, onScan: () -> Unit) {
    if (scan == null) {
        OutlinedButton(onClick = onScan, Modifier.fillMaxWidth()) { Text(stringResource(R.string.saved_scan_all)) }
        return
    }
    SectionCard(null) {
        val progress = scan.progress
        when {
            scan.waiting -> Text(stringResource(R.string.saved_scan_waiting))

            progress == null -> Text(stringResource(R.string.saved_scan_starting))

            else -> Text(
                stringResource(
                    R.string.saved_scan_progress,
                    minOf(progress.done + 1, progress.total),
                    progress.total,
                    progress.label,
                ),
            )
        }
        if (progress == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(progress = {
                progress.done.toFloat() / progress.total
            }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun RuleCard(item: RuleItem, actions: SavedActions) {
    val rule = item.rule
    SoftCard(onClick = { actions.onOpenRule(rule.id) }) {
        Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(
                            R.string.saved_rule_summary,
                            priceText(rule.maxPricePln),
                            rule.minDropVsMedianPct,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                val label = stringResource(R.string.saved_rule_switch, rule.name)
                Switch(
                    rule.enabled,
                    { actions.onEnabled(rule, it) },
                    Modifier.semantics { contentDescription = label },
                )
            }
            item.cheapest?.let { cheapest ->
                Text(
                    stringResource(
                        R.string.saved_rule_cheapest,
                        priceText(cheapest.price),
                        Places.city(cheapest.destination),
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rule.lastStatus?.let { RunStatusTag(it) }
                Text(
                    rule.lastCheckedAt?.let { stringResource(R.string.saved_rule_checked, momentText(it)) }
                        ?: stringResource(R.string.saved_rule_unchecked),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
