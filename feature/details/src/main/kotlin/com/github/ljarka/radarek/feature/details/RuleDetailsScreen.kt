package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.MessageState
import com.github.ljarka.radarek.core.ui.component.OfferCard
import com.github.ljarka.radarek.core.ui.component.PriceChart
import com.github.ljarka.radarek.core.ui.component.RunStatusTag
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SwitchRow
import com.github.ljarka.radarek.core.ui.component.Tag
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.format.hoursText
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.placesText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.weekdayText
import com.github.ljarka.radarek.core.ui.theme.Dimens

class RuleDetailsActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onEnabled: (Boolean) -> Unit = {},
    val onScan: () -> Unit = {},
    val onOpenOffer: (String) -> Unit = {},
)

@Composable
fun RuleDetailsScreen(
    onBack: () -> Unit,
    onOpenOffer: (String) -> Unit,
    onEditRule: (Long) -> Unit,
    viewModel: RuleDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RuleDetailsContent(
        state,
        RuleDetailsActions(
            onBack = onBack,
            onEdit = { (state as? RuleDetailsUiState.Ready)?.let { onEditRule(it.rule.id) } },
            onEnabled = viewModel::setEnabled,
            onScan = viewModel::scanNow,
            onOpenOffer = onOpenOffer,
        ),
    )
}

@Composable
fun RuleDetailsContent(state: RuleDetailsUiState, actions: RuleDetailsActions, modifier: Modifier = Modifier) {
    val ready = state as? RuleDetailsUiState.Ready
    Scaffold(
        modifier = modifier,
        topBar = {
            DetailsTopBar(ready?.rule?.name ?: stringResource(R.string.rule_title), actions.onBack) {
                if (ready != null) {
                    IconButton(onClick = actions.onEdit) { Icon(Icons.Filled.Edit, stringResource(R.string.rule_edit)) }
                }
            }
        },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when (state) {
            RuleDetailsUiState.Loading -> LoadingState(content)
            RuleDetailsUiState.Missing -> MessageState(stringResource(R.string.rule_missing), content)
            is RuleDetailsUiState.Ready -> Rule(state, actions, content)
        }
    }
}

@Composable
private fun Rule(state: RuleDetailsUiState.Ready, actions: RuleDetailsActions, modifier: Modifier) {
    val rule = state.rule
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        if (state.testData) TestDataBanner()
        SectionCard(null) {
            Conditions(rule)
            SwitchRow(stringResource(R.string.rule_enabled), rule.enabled, actions.onEnabled)
        }
        SectionCard(stringResource(R.string.rule_history)) {
            if (state.history.points.isEmpty()) {
                Text(stringResource(R.string.rule_no_history), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                PriceChart(state.history.points, state.stats.median, rule.maxPricePln)
            }
            LastCheck(rule)
        }
        if (state.scanning) LinearProgressIndicator(Modifier.fillMaxWidth())
        OutlinedButton(onClick = actions.onScan, enabled = !state.scanning, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (state.scanning) R.string.rule_scanning else R.string.rule_scan))
        }
        if (state.history.points.isNotEmpty()) StatGrid(ruleStats(state))
        state.history.cheapest?.let { cheapest ->
            Text(stringResource(R.string.rule_cheapest), style = MaterialTheme.typography.titleMedium)
            OfferCard(cheapest, state.cheapestBaggagePln, rating = null, onClick = {
                actions.onOpenOffer(cheapest.offerKey)
            })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Conditions(rule: WatchRule) {
    val to = if (rule.destinations.isEmpty()) {
        stringResource(R.string.rule_anywhere)
    } else {
        placesText(rule.destinations)
    }
    Text("${rule.origins.joinToString("/")} → $to", style = MaterialTheme.typography.titleMedium)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
    ) {
        val basis = if (rule.includeBaggageInAlert) R.string.rule_limit_baggage else R.string.rule_limit
        Tag(stringResource(basis, priceText(rule.maxPricePln)))
        Tag(stringResource(R.string.rule_drop, rule.minDropVsMedianPct))
        val depart = rule.exactDepart
        if (depart != null) {
            Tag(datesText(depart, rule.exactReturn))
        } else {
            Tag(stringResource(R.string.rule_days, rule.tripDays.min(), rule.tripDays.max()))
        }
        if (rule.openJaw) Tag(stringResource(R.string.rule_open_jaw))
        if (rule.separateTickets) Tag(stringResource(R.string.rule_separate_tickets))
        if (!rule.departHours.isAny) Tag(stringResource(R.string.rule_depart_hours, hoursText(rule.departHours)))
        if (!rule.returnHours.isAny) Tag(stringResource(R.string.rule_return_hours, hoursText(rule.returnHours)))
        if (rule.departWeekdays.isNotEmpty()) {
            Tag(
                stringResource(
                    R.string.rule_depart,
                    rule.departWeekdays.sorted().joinToString("/", transform = ::weekdayText),
                ),
            )
        }
        if (rule.returnWeekdays.isNotEmpty()) {
            Tag(
                stringResource(
                    R.string.rule_return,
                    rule.returnWeekdays.sorted().joinToString("/", transform = ::weekdayText),
                ),
            )
        }
        if (rule.directOnly) Tag(stringResource(R.string.rule_direct))
    }
}

@Composable
private fun LastCheck(rule: WatchRule) {
    val at = rule.lastCheckedAt
    Text(
        if (at ==
            null
        ) {
            stringResource(R.string.rule_never_checked)
        } else {
            stringResource(R.string.rule_checked, momentText(at))
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    rule.lastStatus?.let { RunStatusTag(it) }
}

@Composable
private fun ruleStats(state: RuleDetailsUiState.Ready): List<Stat> {
    val none = stringResource(R.string.details_none)
    return listOf(
        Stat(stringResource(R.string.details_low), state.stats.allTimeLow?.let(::priceText) ?: none),
        Stat(stringResource(R.string.rule_median), state.stats.median?.let(::priceText) ?: none),
    )
}
