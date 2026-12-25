package com.github.ljarka.radarek.core.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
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
import com.github.ljarka.radarek.core.model.PlacesChoice
import com.github.ljarka.radarek.core.model.TypicalWeather
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.placesText
import com.github.ljarka.radarek.core.ui.map.MiniMap

/** What can be added with one tap, and [onSaveGroup] to keep the current choice under a name. */
class PlacesShortcuts(
    val home: List<String> = emptyList(),
    val groups: List<AirportGroup> = emptyList(),
    val onSaveGroup: ((String) -> Unit)? = null,
)

/**
 * One end of the trip as a map card. A tap opens the full screen with [shortcuts] and every country, region and
 * airport, as a map or a list. Nothing chosen as the destination means anywhere.
 * [weather] is what to expect there on the dates of the trip.
 */
@Composable
fun AirportPicker(
    end: RouteEnd,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    shortcuts: PlacesShortcuts = PlacesShortcuts(),
    weather: List<TypicalWeather> = emptyList(),
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val text = when {
        selected.isNotEmpty() -> placesText(selected)
        end == RouteEnd.TO -> stringResource(R.string.places_anywhere)
        else -> stringResource(R.string.places_none)
    }
    MiniMap(selected, end, text, onOpen = { open = true }, modifier, weather)
    if (open) {
        PlacesDialog(onClose = { open = false }) {
            PlacesContent(end, selected, onChange, { open = false }, startMode = PlacesMode.MAP, shortcuts = shortcuts)
        }
    }
}

@Composable
internal fun ChosenChips(choice: PlacesChoice, onChange: (PlacesChoice) -> Unit) {
    choice.areas.forEach { area ->
        val total = area.airports.size
        val taken = area.airports.count(choice.airports::contains)
        val count = if (taken == total) "$total" else stringResource(R.string.places_taken, taken, total)
        ChosenChip("${area.name} ($count)", area.name) { onChange(choice.without(area.airports)) }
    }
    choice.singles.forEach { code ->
        ChosenChip(airportLabel(code), Places.city(code)) { onChange(choice.without(listOf(code))) }
    }
}

@Composable
private fun ChosenChip(label: String, name: String, onRemove: () -> Unit) = InputChip(
    selected = true,
    onClick = onRemove,
    label = { Text(label) },
    trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.remove_airport, name)) },
)

internal fun airportLabel(code: String): String = Places.city(code).let { if (it == code) code else "$it ($code)" }
