package com.github.ljarka.radarek.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SearchPreset
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.isFar
import com.github.ljarka.radarek.core.model.withoutFilters
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.AirportPicker
import com.github.ljarka.radarek.core.ui.component.HoursSlider
import com.github.ljarka.radarek.core.ui.component.NameDialog
import com.github.ljarka.radarek.core.ui.component.PillTabs
import com.github.ljarka.radarek.core.ui.component.PlacesShortcuts
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.SteadyRangeSlider
import com.github.ljarka.radarek.core.ui.component.SteadySlider
import com.github.ljarka.radarek.core.ui.component.SwitchRow
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.WeekdayPicker
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.format.daysText
import com.github.ljarka.radarek.core.ui.format.shortDayText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

private val Airlines = listOf("FR", "W6", "LO", "U2", "EW")
private const val MAX_MONTHS = 6
private const val MAX_TRIP_DAYS = 30
private val FarStay = 7..21
private const val MAX_PASSENGERS = 9
private val ButtonHeight = 56.dp
private val CellPadding = 13.dp

/** The whole form fits one screen: both maps, the dates and the button. The rest opens from below. */
@Composable
internal fun SearchForm(state: SearchUiState, actions: SearchActions, modifier: Modifier = Modifier) {
    val query = state.query
    var sheet by rememberSaveable { mutableStateOf<FormSheet?>(null) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM - Dimens.SpaceXs)) {
        SoftCard {
            Row {
                FormCell(rememberVectorPainter(Icons.Filled.DateRange), R.string.search_when, whenText(query)) {
                    sheet = FormSheet.DATES
                }
                FormCell(painterResource(CoreR.drawable.ic_night), R.string.search_stay, stayText(query)) {
                    sheet = FormSheet.DATES
                }
            }
        }
        AirportPicker(
            RouteEnd.FROM,
            query.origins,
            { actions.onQuery(query.copy(origins = it)) },
            shortcuts = PlacesShortcuts(home = state.homeAirports),
            weather = state.weatherFrom,
        )
        AirportPicker(
            RouteEnd.TO,
            query.destinations,
            { actions.onQuery(query.copy(destinations = it)) },
            shortcuts = PlacesShortcuts(groups = state.groups, onSaveGroup = actions.onSaveGroup),
            weather = state.weatherTo,
        )
        if (query.isFar) FarHint(query, actions.onQuery)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Button(actions.onSearch, Modifier.weight(1f).height(ButtonHeight), enabled = state.canSearch) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Text(
                    stringResource(R.string.search_button),
                    Modifier.padding(start = Dimens.SpaceS),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            FiltersButton(query.activeFilters()) { sheet = FormSheet.FILTERS }
        }
        Presets(state.presets, actions)
    }
    sheet?.let { FormBottomSheet(it, query, state.serverOn, actions.onQuery) { sheet = null } }
}

internal enum class FormSheet { DATES, FILTERS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FormBottomSheet(
    sheet: FormSheet,
    query: SearchQuery,
    serverOn: Boolean,
    onQuery: (SearchQuery) -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        SheetContent(sheet, query, serverOn, onQuery)
    }
}

@Composable
internal fun SheetContent(sheet: FormSheet, query: SearchQuery, serverOn: Boolean, onQuery: (SearchQuery) -> Unit) =
    Column(
        Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().imePadding()
            .padding(horizontal = Dimens.SpaceL).padding(bottom = Dimens.SpaceL),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        when (sheet) {
            FormSheet.DATES -> DatesSection(query, onQuery)
            FormSheet.FILTERS -> FiltersSection(query, serverOn, onQuery)
        }
    }

@Composable
private fun RowScope.FormCell(icon: Painter, title: Int, value: String, onClick: () -> Unit) = Row(
    Modifier.weight(1f).clickable(onClick = onClick).padding(horizontal = Dimens.SpaceM, vertical = CellPadding),
    horizontalArrangement = Arrangement.spacedBy(CellPadding),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun FiltersButton(active: Int, onClick: () -> Unit) {
    val name = stringResource(R.string.search_filters)
    BadgedBox(badge = { if (active > 0) Badge { Text(active.toString()) } }) {
        Surface(
            onClick,
            Modifier.size(ButtonHeight),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(Dimens.Hairline, MaterialTheme.colorScheme.outlineVariant),
        ) { Icon(painterResource(CoreR.drawable.ic_tune), name, Modifier.padding(Dimens.SpaceM)) }
    }
}

/** How many filters differ from a plain search. */
internal fun SearchQuery.activeFilters(): Int = withoutFilters().let { plain ->
    listOf(
        openJaw,
        separateTickets,
        directOnly != plain.directOnly,
        maxPricePln != null,
        passengers > 1,
        airlines.isNotEmpty(),
    ).count { it }
}

@Composable
private fun whenText(query: SearchQuery): String {
    val depart = query.exactDepart
        ?: return pluralStringResource(R.plurals.search_months_short, query.monthsAhead, query.monthsAhead)
    return listOfNotNull(depart, query.exactReturn).joinToString(" – ", transform = ::shortDayText)
}

@Composable
private fun stayText(query: SearchQuery): String = if (query.tripLength.first == query.tripLength.last) {
    daysText(query.tripLength.first)
} else {
    stringResource(R.string.search_days_range, query.tripLength.first, query.tripLength.last)
}

/** Says why changes are on, and offers a longer stay: nobody flies to Australia for a weekend. */
@Composable
private fun FarHint(query: SearchQuery, onQuery: (SearchQuery) -> Unit) = Column(
    Modifier.padding(horizontal = Dimens.SpaceXs),
) {
    Text(
        stringResource(if (query.directOnly) R.string.search_far_direct else R.string.search_far),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (query.exactDepart == null && query.maxTripDays < FarStay.first) {
        TextButton(onClick = { onQuery(query.copy(minTripDays = FarStay.first, maxTripDays = FarStay.last)) }) {
            Text(stringResource(R.string.search_far_stay, FarStay.first, FarStay.last))
        }
    }
}

@Composable
private fun Presets(presets: List<SearchPreset>, actions: SearchActions) {
    var naming by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        presets.forEach { preset ->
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
        TextButton(onClick = { naming = true }) { Text(stringResource(R.string.search_save_preset)) }
    }
    if (naming) {
        NameDialog(
            stringResource(R.string.search_preset_name),
            onConfirm = {
                actions.onSavePreset(it)
                naming = false
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun DatesSection(query: SearchQuery, onQuery: (SearchQuery) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val exact = query.exactDepart != null
    Text(stringResource(R.string.search_dates_title), style = MaterialTheme.typography.headlineSmall)
    PillTabs(
        listOf(stringResource(R.string.search_flexible), stringResource(R.string.search_exact)),
        if (exact) 1 else 0,
        onSelect = { if (it == 1) picking = true else onQuery(query.copy(exactDepart = null, exactReturn = null)) },
    )
    val depart = query.exactDepart
    if (depart != null) {
        OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.DateRange, contentDescription = null)
            Text(" " + datesText(depart, query.exactReturn))
        }
    } else {
        FlexibleDates(query, onQuery)
    }
    HoursSlider(stringResource(R.string.search_depart_hours), query.departHours, {
        onQuery(query.copy(departHours = it))
    })
    HoursSlider(stringResource(R.string.search_return_hours), query.returnHours, {
        onQuery(query.copy(returnHours = it))
    })
    if (picking) {
        TripDatesDialog(
            query = query,
            onPick = { from, to ->
                onQuery(query.copy(exactDepart = from, exactReturn = to))
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun FlexibleDates(query: SearchQuery, onQuery: (SearchQuery) -> Unit) {
    val months = pluralStringResource(R.plurals.search_months, query.monthsAhead, query.monthsAhead)
    Text(months, style = MaterialTheme.typography.bodyMedium)
    SteadySlider(
        value = query.monthsAhead.toFloat(),
        onValueChange = { onQuery(query.copy(monthsAhead = it.roundToInt())) },
        valueRange = 1f..MAX_MONTHS.toFloat(),
        steps = MAX_MONTHS - 2,
        modifier = Modifier.semantics { contentDescription = months },
    )
    val stay = stringResource(R.string.search_trip_days, query.minTripDays, query.maxTripDays)
    Text(stay, style = MaterialTheme.typography.bodyMedium)
    SteadyRangeSlider(
        value = query.minTripDays.toFloat()..query.maxTripDays.toFloat(),
        onValueChange = {
            onQuery(query.copy(minTripDays = it.start.roundToInt(), maxTripDays = it.endInclusive.roundToInt()))
        },
        valueRange = 1f..MAX_TRIP_DAYS.toFloat(),
        steps = MAX_TRIP_DAYS - 2,
        modifier = Modifier.semantics { contentDescription = stay },
    )
    WeekdayPicker(stringResource(R.string.search_depart_days), query.departWeekdays, {
        onQuery(query.copy(departWeekdays = it))
    })
    WeekdayPicker(stringResource(R.string.search_return_days), query.returnWeekdays, {
        onQuery(query.copy(returnWeekdays = it))
    })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TripDatesDialog(query: SearchQuery, onPick: (LocalDate, LocalDate) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberDateRangePickerState(query.exactDepart?.toUtcMillis(), query.exactReturn?.toUtcMillis())
    val from = picker.selectedStartDateMillis?.toUtcDate()
    val to = picker.selectedEndDateMillis?.toUtcDate()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                if (from != null &&
                    to != null
                ) {
                    onPick(from, to)
                }
            }, enabled = from != null && to != null) {
                Text(stringResource(R.string.search_pick))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) }
        },
    ) {
        DateRangePicker(picker, Modifier.weight(1f), title = null, showModeToggle = false)
    }
}

/** The date picker counts in midnights of UTC. */
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltersSection(query: SearchQuery, serverOn: Boolean, onQuery: (SearchQuery) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.search_filters),
            Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
        )
        TextButton(onClick = { onQuery(query.withoutFilters()) }, enabled = query.activeFilters() > 0) {
            Text(stringResource(R.string.search_clear_filters))
        }
    }
    SwitchRow(
        stringResource(R.string.search_open_jaw),
        query.openJaw,
        { onQuery(query.copy(openJaw = it)) },
        supporting = stringResource(R.string.search_open_jaw_hint),
    )
    SwitchRow(
        stringResource(R.string.search_separate_tickets),
        query.separateTickets,
        { onQuery(query.copy(separateTickets = it)) },
        supporting = stringResource(
            if (serverOn) R.string.search_separate_tickets_hint else R.string.search_separate_tickets_no_server,
        ),
    )
    SwitchRow(stringResource(R.string.search_direct), query.directOnly, { onQuery(query.copy(directOnly = it)) })
    PriceField(stringResource(R.string.search_max_price), query.maxPricePln, {
        onQuery(query.copy(maxPricePln = it))
    })
    PassengerRow(query.passengers) { onQuery(query.copy(passengers = it)) }
    Column {
        Text(
            stringResource(R.string.search_airlines),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Airlines.forEach { code ->
                val chosen = code in query.airlines
                ToggleChip(Places.airline(code), chosen) {
                    onQuery(query.copy(airlines = if (chosen) query.airlines - code else query.airlines + code))
                }
            }
        }
    }
}

@Composable
private fun PassengerRow(passengers: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.search_passengers),
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        val fewer = stringResource(R.string.search_fewer_passengers)
        IconButton(
            onClick = { onChange(passengers - 1) },
            enabled = passengers > 1,
            modifier = Modifier.semantics { contentDescription = fewer },
        ) { Text("−", style = MaterialTheme.typography.titleLarge) }
        Text(passengers.toString(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        val more = stringResource(R.string.search_more_passengers)
        IconButton(
            onClick = { onChange(passengers + 1) },
            enabled = passengers < MAX_PASSENGERS,
            modifier = Modifier.semantics { contentDescription = more },
        ) { Text("+", style = MaterialTheme.typography.titleLarge) }
    }
}
