package com.github.ljarka.radarek.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.ui.component.AirportPicker
import com.github.ljarka.radarek.core.ui.component.HoursSlider
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SwitchRow
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.WeekdayPicker
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.roundToInt

private val Airlines = listOf("FR", "W6", "LO")
private const val MAX_MONTHS = 6
private const val MAX_TRIP_DAYS = 14
private const val MAX_PASSENGERS = 9

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteSection(state: SearchUiState, onQuery: (SearchQuery) -> Unit, onSaveGroup: () -> Unit) {
    val query = state.query
    SectionCard(stringResource(R.string.search_from), end = RouteEnd.FROM) {
        AirportPicker(RouteEnd.FROM, query.origins, {
            onQuery(query.copy(origins = it))
        }, suggestions = state.homeAirports)
    }
    SectionCard(stringResource(R.string.search_to), end = RouteEnd.TO) {
        AirportPicker(
            end = RouteEnd.TO,
            selected = query.destinations,
            onChange = { onQuery(query.copy(destinations = it)) },
            groups = state.groups,
            leading = {
                ToggleChip(stringResource(R.string.search_anywhere), query.anywhere) {
                    onQuery(query.copy(destinations = emptyList()))
                }
            },
        )
        if (Regions.summarize(query.destinations, state.groups).let { it.groups.size + it.airports.size } > 1) {
            TextButton(onClick = onSaveGroup) { Text(stringResource(R.string.search_save_group)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DatesSection(query: SearchQuery, onQuery: (SearchQuery) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val exact = query.exactDepart != null
    SectionCard(stringResource(R.string.search_when)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !exact,
                onClick = { onQuery(query.copy(exactDepart = null, exactReturn = null)) },
                shape = SegmentedButtonDefaults.itemShape(0, 2),
            ) { Text(stringResource(R.string.search_flexible)) }
            SegmentedButton(
                selected = exact,
                onClick = { picking = true },
                shape = SegmentedButtonDefaults.itemShape(1, 2),
            ) { Text(stringResource(R.string.search_exact)) }
        }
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
    }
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
    Slider(
        value = query.monthsAhead.toFloat(),
        onValueChange = { onQuery(query.copy(monthsAhead = it.roundToInt())) },
        valueRange = 1f..MAX_MONTHS.toFloat(),
        steps = MAX_MONTHS - 2,
        modifier = Modifier.semantics { contentDescription = months },
    )
    val stay = stringResource(R.string.search_trip_days, query.minTripDays, query.maxTripDays)
    Text(stay, style = MaterialTheme.typography.bodyMedium)
    RangeSlider(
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
            TextButton(onClick = onDismiss) { Text(stringResource(com.github.ljarka.radarek.core.ui.R.string.cancel)) }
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
internal fun FiltersSection(query: SearchQuery, onQuery: (SearchQuery) -> Unit) {
    SectionCard(stringResource(R.string.search_filters)) {
        SwitchRow(
            stringResource(R.string.search_open_jaw),
            query.openJaw,
            { onQuery(query.copy(openJaw = it)) },
            supporting = stringResource(R.string.search_open_jaw_hint),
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
                    ToggleChip(Places.airline(code), code in query.airlines) {
                        onQuery(
                            query.copy(
                                airlines = if (code in
                                    query.airlines
                                ) {
                                    query.airlines - code
                                } else {
                                    query.airlines + code
                                },
                            ),
                        )
                    }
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
