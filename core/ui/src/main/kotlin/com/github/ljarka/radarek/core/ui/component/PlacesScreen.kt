package com.github.ljarka.radarek.core.ui.component

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TriStateCheckbox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.MAX_ORIGINS
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.PlacesChoice
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.map.MapLevel
import com.github.ljarka.radarek.core.ui.theme.Dimens

enum class PlacesMode(@param:StringRes val title: Int) { LIST(R.string.places_list), MAP(R.string.places_map) }

/** The whole screen, also under the system bars, because a map in a small window is hard to tap. */
@Composable
internal fun PlacesDialog(onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val surface = MaterialTheme.colorScheme.surface
        SideEffect {
            // A dialog has its own window, which would keep white icons on a light background.
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = surface.luminance() > HALF
                isAppearanceLightNavigationBars = surface.luminance() > HALF
            }
        }
        Surface(Modifier.fillMaxSize(), color = surface) { Box(Modifier.safeDrawingPadding()) { content() } }
    }
}

private const val HALF = 0.5f
private val KindOrder =
    listOf(RegionKind.CONTINENT, RegionKind.COUNTRY, RegionKind.REGION, RegionKind.ARCHIPELAGO)
private val ModesWidth = 168.dp

/** Everything there is to choose from, as a list with search or as a map. Changes count at once. */
@Composable
fun PlacesContent(
    end: RouteEnd,
    selected: List<String>,
    onChange: (List<String>) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    startMode: PlacesMode = PlacesMode.LIST,
    startLevel: MapLevel = if (end == RouteEnd.FROM) MapLevel.AIRPORT else MapLevel.COUNTRY,
    startText: String = "",
    shortcuts: PlacesShortcuts = PlacesShortcuts(),
) {
    var mode by rememberSaveable { mutableStateOf(startMode) }
    var tooMany by rememberSaveable { mutableStateOf(false) }
    val limit = if (end == RouteEnd.FROM) MAX_ORIGINS else Int.MAX_VALUE
    var last by remember { mutableStateOf<PlacesChoice?>(null) }
    // The caller keeps only airports; which areas they stand for is known here, or read back from them.
    val choice = remember(selected, last) {
        last?.takeIf { it.airports == selected } ?: PlacesChoice.of(selected, limit, shortcuts.groups)
    }
    val change: (PlacesChoice?) -> Unit = { wanted ->
        tooMany = wanted == null
        if (wanted != null) {
            last = wanted
            if (wanted.airports != selected) onChange(wanted.airports)
        }
    }
    val toggle: (AirportGroup) -> Unit = { change(choice.toggled(it)) }
    Column(modifier.fillMaxSize()) {
        Header(end, mode, onMode = { mode = it }, onClose = onClose)
        when (mode) {
            PlacesMode.LIST -> PlacesList(choice, toggle, startText, Modifier.weight(1f))
            PlacesMode.MAP -> PlacesMap(choice, end, shortcuts.home, toggle, Modifier.weight(1f), startLevel)
        }
        QuickChoice(end, choice, change, shortcuts)
        if (tooMany) {
            Text(
                pluralStringResource(R.plurals.places_too_many, limit, limit),
                Modifier.padding(horizontal = Dimens.SpaceM),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Button(onClose, Modifier.fillMaxWidth().padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS)) {
            Text(pluralStringResource(R.plurals.places_done, selected.size, selected.size))
        }
    }
}

/** What is chosen, to be removed with a tap, then what can be added with a tap. */
@Composable
private fun QuickChoice(
    end: RouteEnd,
    choice: PlacesChoice,
    onChange: (PlacesChoice?) -> Unit,
    shortcuts: PlacesShortcuts,
) {
    var naming by rememberSaveable { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.SpaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (end == RouteEnd.TO) {
            ToggleChip(stringResource(R.string.places_anywhere), choice.covered.isEmpty()) {
                onChange(choice.without(choice.covered))
            }
        }
        ChosenChips(choice, onChange)
        shortcuts.groups.filterNot { choice.covered.containsAll(it.airports) }.forEach { group ->
            ToggleChip(group.name, false) { onChange(choice.toggled(group)) }
        }
        shortcuts.home.filterNot(choice.airports::contains).forEach { code ->
            ToggleChip(airportLabel(code), false) { onChange(choice.toggled(AirportGroup(code, listOf(code)))) }
        }
        if (shortcuts.onSaveGroup != null && choice.areas.size + choice.singles.size > 1) {
            TextButton(onClick = { naming = true }) { Text(stringResource(R.string.places_save_group)) }
        }
    }
    if (naming) {
        NameDialog(
            title = stringResource(R.string.places_group_name),
            onConfirm = {
                shortcuts.onSaveGroup?.invoke(it)
                naming = false
            },
            onDismiss = { naming = false },
        )
    }
}

@Composable
private fun Header(end: RouteEnd, mode: PlacesMode, onMode: (PlacesMode) -> Unit, onClose: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = Dimens.SpaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClose) { Icon(Icons.Filled.Close, stringResource(R.string.close)) }
        Icon(painterResource(end.icon), contentDescription = null, tint = end.color())
        Text(stringResource(end.title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        PillTabs(
            PlacesMode.entries.map { stringResource(it.title) },
            mode.ordinal,
            { onMode(PlacesMode.entries[it]) },
            Modifier.width(ModesWidth),
        )
    }
}

/** Ready groups by kind, or whatever matches the typed text. */
@Composable
private fun PlacesList(
    choice: PlacesChoice,
    onToggle: (AirportGroup) -> Unit,
    startText: String,
    modifier: Modifier = Modifier,
) {
    var text by rememberSaveable { mutableStateOf(startText) }
    var kind by rememberSaveable { mutableStateOf(RegionKind.COUNTRY) }
    val groups = if (text.isBlank()) Regions.groups.getValue(kind) else Regions.find(text)
    val airports = Places.find(text).ifEmpty { listOfNotNull(Places.airportCode(text)) }
    Column(modifier.padding(horizontal = Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text(stringResource(R.string.places_find)) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (text.isBlank()) KindChips(kind) { kind = it }
        LazyColumn(Modifier.weight(1f)) {
            items(groups, key = { it.name + it.airports.size }) { group ->
                val count = group.airports.size
                val state = when {
                    choice.covered.containsAll(group.airports) -> ToggleableState.On
                    group.airports.any(choice.covered::contains) -> ToggleableState.Indeterminate
                    else -> ToggleableState.Off
                }
                PlaceRow(group.name, pluralStringResource(R.plurals.places_airports, count, count), state) {
                    onToggle(group)
                }
            }
            items(airports, key = { it }) { code ->
                val state = ToggleableState(code in choice.airports)
                PlaceRow(Places.city(code), listOfNotNull(code, Regions.countryOf(code)).joinToString(), state) {
                    onToggle(AirportGroup(code, listOf(code)))
                }
            }
        }
    }
}

@Composable
private fun KindChips(chosen: RegionKind, onChoose: (RegionKind) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
    ) {
        // From the widest: at the end of the row nobody finds the continents.
        KindOrder.forEach { kind ->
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
