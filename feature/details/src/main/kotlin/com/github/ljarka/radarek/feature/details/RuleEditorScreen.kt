package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.ui.component.AirportPicker
import com.github.ljarka.radarek.core.ui.component.HoursSlider
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.PlacesShortcuts
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SteadyRangeSlider
import com.github.ljarka.radarek.core.ui.component.SteadySlider
import com.github.ljarka.radarek.core.ui.component.SwitchRow
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.WeekdayPicker
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlin.math.roundToInt

@Composable
fun RuleEditorScreen(onBack: () -> Unit, viewModel: RuleEditorViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    RuleEditorContent(
        state = state,
        actions = RuleEditorActions(
            onChange = viewModel::change,
            onMaxPrice = viewModel::setMaxPrice,
            onCheckPrices = viewModel::checkPrices,
            onSave = { viewModel.save(onBack) },
            onDelete = { viewModel.delete(onBack) },
            onBack = onBack,
        ),
    )
}

class RuleEditorActions(
    val onChange: (WatchRule) -> Unit = {},
    val onMaxPrice: (Double?) -> Unit = {},
    val onCheckPrices: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onBack: () -> Unit = {},
)

@Composable
fun RuleEditorContent(state: RuleEditorUiState, actions: RuleEditorActions, modifier: Modifier = Modifier) {
    val rule = state.rule
    Scaffold(
        modifier = modifier,
        topBar = {
            DetailsTopBar(stringResource(R.string.editor_title), actions.onBack) {
                if (rule != null && rule.id != RuleEditorViewModel.NEW_RULE) {
                    IconButton(onClick = actions.onDelete) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.editor_delete))
                    }
                }
            }
        },
        bottomBar = {
            Button(
                onClick = actions.onSave,
                enabled = state.valid,
                modifier = Modifier.fillMaxWidth().padding(Dimens.SpaceM),
            ) {
                Text(stringResource(R.string.editor_save))
            }
        },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        if (rule == null) {
            LoadingState(content)
        } else {
            Column(
                content.imePadding().verticalScroll(rememberScrollState()).padding(Dimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
            ) {
                RouteFields(rule, state, actions.onChange)
                DateFields(rule, actions.onChange)
                AlertFields(rule, state, actions)
            }
        }
    }
}

@Composable
private fun RouteFields(rule: WatchRule, state: RuleEditorUiState, onChange: (WatchRule) -> Unit) {
    SectionCard(stringResource(R.string.editor_route)) {
        // Typed here first: the rule comes back a moment later and would swallow fast typing.
        var name by rememberSaveable(rule.id) { mutableStateOf(rule.name) }
        OutlinedTextField(
            value = name,
            onValueChange = {
                name = it
                onChange(rule.copy(name = it))
            },
            label = { Text(stringResource(R.string.editor_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        AirportPicker(
            RouteEnd.FROM,
            rule.origins,
            { onChange(rule.copy(origins = it)) },
            shortcuts = PlacesShortcuts(home = state.homeAirports),
        )
        AirportPicker(
            RouteEnd.TO,
            rule.destinations,
            { onChange(rule.copy(destinations = it)) },
            shortcuts = PlacesShortcuts(groups = state.groups),
        )
        SwitchRow(
            stringResource(R.string.editor_open_jaw),
            rule.openJaw,
            { onChange(rule.copy(openJaw = it)) },
            supporting = stringResource(R.string.editor_open_jaw_hint),
        )
        SwitchRow(
            stringResource(R.string.editor_separate_tickets),
            rule.separateTickets,
            { onChange(rule.copy(separateTickets = it)) },
            supporting = stringResource(
                if (state.serverOn) {
                    R.string.editor_separate_tickets_hint
                } else {
                    R.string.editor_separate_tickets_no_server
                },
            ),
        )
        SwitchRow(stringResource(R.string.editor_direct), rule.directOnly, { onChange(rule.copy(directOnly = it)) })
    }
}

@Composable
private fun DateFields(rule: WatchRule, onChange: (WatchRule) -> Unit) {
    SectionCard(stringResource(R.string.editor_dates)) {
        val depart = rule.exactDepart
        if (depart != null) {
            Text(datesText(depart, rule.exactReturn))
            TextButton(onClick = { onChange(rule.copy(exactDepart = null, exactReturn = null)) }) {
                Text(stringResource(R.string.editor_flexible))
            }
        } else {
            FlexibleDates(rule, onChange)
        }
        HoursSlider(stringResource(R.string.editor_depart_hours), rule.departHours, {
            onChange(rule.copy(departHours = it))
        })
        HoursSlider(stringResource(R.string.editor_return_hours), rule.returnHours, {
            onChange(rule.copy(returnHours = it))
        })
    }
}

@Composable
private fun FlexibleDates(rule: WatchRule, onChange: (WatchRule) -> Unit) {
    val months = stringResource(R.string.editor_months, rule.monthsAhead)
    LabeledSlider(months, rule.monthsAhead, 1..MAX_MONTHS) { onChange(rule.copy(monthsAhead = it)) }
    val first = rule.tripDays.min()
    val last = rule.tripDays.max()
    val stay = stringResource(R.string.editor_days, first, last)
    Text(stay)
    SteadyRangeSlider(
        value = first.toFloat()..last.toFloat(),
        onValueChange = {
            onChange(rule.copy(tripDays = (it.start.roundToInt()..it.endInclusive.roundToInt()).toList()))
        },
        valueRange = 1f..MAX_TRIP_DAYS.toFloat(),
        steps = MAX_TRIP_DAYS - 2,
        modifier = Modifier.semantics { contentDescription = stay },
    )
    WeekdayPicker(stringResource(R.string.editor_depart), rule.departWeekdays, {
        onChange(rule.copy(departWeekdays = it))
    })
    WeekdayPicker(stringResource(R.string.editor_return), rule.returnWeekdays, {
        onChange(rule.copy(returnWeekdays = it))
    })
}

@Composable
private fun AlertFields(rule: WatchRule, state: RuleEditorUiState, actions: RuleEditorActions) {
    val onChange = actions.onChange
    SectionCard(stringResource(R.string.editor_alert)) {
        PriceLimit(rule, state, actions)
        SwitchRow(
            stringResource(R.string.editor_baggage),
            rule.includeBaggageInAlert,
            { onChange(rule.copy(includeBaggageInAlert = it)) },
            supporting = stringResource(R.string.editor_baggage_hint),
        )
        LabeledSlider(
            stringResource(R.string.editor_drop, rule.minDropVsMedianPct),
            rule.minDropVsMedianPct / STEP,
            0..MAX_DROP / STEP,
        ) {
            onChange(rule.copy(minDropVsMedianPct = it * STEP))
        }
        Label(stringResource(R.string.editor_drop_hint))
        LabeledSlider(
            stringResource(R.string.editor_cooldown, rule.cooldownHours),
            rule.cooldownHours / HALF_DAY,
            1..MAX_COOLDOWN / HALF_DAY,
        ) {
            onChange(rule.copy(cooldownHours = it * HALF_DAY))
        }
    }
}

@Composable
private fun LabeledSlider(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Column {
        Text(label)
        SteadySlider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

@Composable
private fun Label(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

private const val MAX_MONTHS = 6
private const val MAX_TRIP_DAYS = 30
private const val STEP = 5
private const val MAX_DROP = 60
private const val HALF_DAY = 12
private const val MAX_COOLDOWN = 168
