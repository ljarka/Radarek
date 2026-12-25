package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.map.MiniMap
import com.github.ljarka.radarek.core.ui.theme.Dimens

/**
 * Chosen airports on a small map and as removable chips, with [suggestions] and [groups] to add at once.
 * A tap on the map or on "add" opens the full screen with every country, region and airport.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AirportPicker(
    end: RouteEnd,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    suggestions: List<String> = emptyList(),
    groups: List<AirportGroup> = emptyList(),
    leading: @Composable () -> Unit = {},
) {
    var open by rememberSaveable { mutableStateOf<PlacesMode?>(null) }
    val chosen = Regions.summarize(selected, groups)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        MiniMap(selected, end, onOpen = { open = PlacesMode.MAP })
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            leading()
            ChosenChips(chosen, selected, onChange)
            groups.filterNot { selected.containsAll(it.airports) }.forEach { group ->
                FilterChip(false, { onChange((selected + group.airports).distinct()) }, { Text(group.name) })
            }
            suggestions.filterNot(selected::contains).forEach { code ->
                FilterChip(false, onClick = { onChange(selected + code) }, label = { Text(airportLabel(code)) })
            }
            AssistChip(
                onClick = { open = PlacesMode.LIST },
                label = { Text(stringResource(R.string.add_airport)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
            )
        }
    }
    open?.let { mode ->
        PlacesDialog(onClose = { open = null }) {
            PlacesContent(end, selected, onChange, onClose = { open = null }, startMode = mode, home = suggestions)
        }
    }
}

@Composable
internal fun ChosenChips(chosen: Regions.Summary, selected: List<String>, onChange: (List<String>) -> Unit) {
    chosen.groups.forEach { group ->
        ChosenChip("${group.name} (${group.airports.size})", group.name) { onChange(selected - group.airports.toSet()) }
    }
    chosen.airports.forEach { code ->
        ChosenChip(airportLabel(code), Places.city(code)) { onChange(selected - code) }
    }
}

@Composable
private fun ChosenChip(label: String, name: String, onRemove: () -> Unit) = InputChip(
    selected = true,
    onClick = onRemove,
    label = { Text(label) },
    trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.remove_airport, name)) },
)

private fun airportLabel(code: String): String = Places.city(code).let { if (it == code) code else "$it ($code)" }
