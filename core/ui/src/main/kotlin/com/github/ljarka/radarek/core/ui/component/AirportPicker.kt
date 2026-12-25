package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.theme.Dimens

/**
 * Chosen airports as removable chips, with [suggestions] to add and a sheet to find any other. With
 * [groups] whole countries and regions can be chosen too, and each is shown as one chip.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AirportPicker(
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    suggestions: List<String> = emptyList(),
    groups: List<AirportGroup>? = null,
    leading: @Composable () -> Unit = {},
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val chosen = if (groups == null) Regions.Summary(emptyList(), selected) else Regions.summarize(selected, groups)
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        leading()
        chosen.groups.forEach { group ->
            ChosenChip(group.label(), group.name) { onChange(selected - group.airports.toSet()) }
        }
        chosen.airports.forEach { code ->
            ChosenChip(airportLabel(code), Places.city(code)) { onChange(selected - code) }
        }
        groups.orEmpty().filterNot { selected.containsAll(it.airports) }.forEach { group ->
            FilterChip(false, { onChange((selected + group.airports).distinct()) }, { Text(group.name) })
        }
        suggestions.filterNot(selected::contains).forEach { code ->
            FilterChip(selected = false, onClick = { onChange(selected + code) }, label = { Text(airportLabel(code)) })
        }
        AssistChip(
            onClick = { adding = true },
            label = { Text(stringResource(R.string.add_airport)) },
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
        )
    }
    if (adding) PlacesSheet(selected, groups != null, onChange, onClose = { adding = false })
}

@Composable
private fun ChosenChip(label: String, name: String, onRemove: () -> Unit) = InputChip(
    selected = true,
    onClick = onRemove,
    label = { Text(label) },
    trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.remove_airport, name)) },
)

private fun AirportGroup.label() = "$name (${airports.size})"

private fun airportLabel(code: String): String = Places.city(code).let { if (it == code) code else "$it ($code)" }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacesSheet(
    selected: List<String>,
    withRegions: Boolean,
    onChange: (List<String>) -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        PlacesContent(selected, withRegions, onChange, onClose)
    }
}

/** What the sheet shows: ready groups by kind, or whatever matches the typed text. */
@Composable
fun PlacesContent(
    selected: List<String>,
    withRegions: Boolean,
    onChange: (List<String>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    startText: String = "",
) {
    var text by rememberSaveable { mutableStateOf(startText) }
    var kind by rememberSaveable { mutableStateOf(RegionKind.COUNTRY) }
    val groups = when {
        !withRegions -> emptyList()
        text.isBlank() -> Regions.groups.getValue(kind)
        else -> Regions.find(text)
    }
    val airports = Places.find(text).ifEmpty { listOfNotNull(Places.airportCode(text)) }
    Column(modifier.padding(horizontal = Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(if (withRegions) R.string.places_find else R.string.places_find_airport)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (withRegions && text.isBlank()) KindChips(kind) { kind = it }
        LazyColumn(Modifier.weight(1f)) {
            items(groups, key = { it.name + it.airports.size }) { group ->
                val count = group.airports.size
                val state = when (group.airports.count(selected::contains)) {
                    0 -> ToggleableState.Off
                    count -> ToggleableState.On
                    else -> ToggleableState.Indeterminate
                }
                PlaceRow(group.name, pluralStringResource(R.plurals.places_airports, count, count), state) {
                    onChange(selected.toggled(group.airports, state))
                }
            }
            items(airports, key = { it }) { code ->
                val state = ToggleableState(code in selected)
                PlaceRow(Places.city(code), listOfNotNull(code, Regions.countryOf(code)).joinToString(), state) {
                    onChange(selected.toggled(listOf(code), state))
                }
            }
        }
        Button(onClose, Modifier.fillMaxWidth().padding(bottom = Dimens.SpaceM)) {
            Text(pluralStringResource(R.plurals.places_done, selected.size, selected.size))
        }
    }
}

private fun List<String>.toggled(airports: List<String>, state: ToggleableState): List<String> =
    if (state == ToggleableState.On) this - airports.toSet() else (this + airports).distinct()

@Composable
private fun KindChips(chosen: RegionKind, onChoose: (RegionKind) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
    ) {
        RegionKind.entries.forEach { kind ->
            val name = when (kind) {
                RegionKind.COUNTRY -> R.string.places_countries
                RegionKind.REGION -> R.string.places_regions
                RegionKind.ARCHIPELAGO -> R.string.places_archipelagos
                RegionKind.CONTINENT -> R.string.places_continents
            }
            ToggleChip(stringResource(name), kind == chosen) { onChoose(kind) }
        }
    }
}

@Composable
private fun PlaceRow(name: String, detail: String, state: ToggleableState, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().triStateToggleable(state, role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        TriStateCheckbox(state, onClick = null)
    }
}
