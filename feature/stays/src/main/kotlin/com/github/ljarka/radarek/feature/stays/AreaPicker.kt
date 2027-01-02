package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.PillTabs
import com.github.ljarka.radarek.core.ui.component.PlacesDialog
import com.github.ljarka.radarek.core.ui.map.PolandMap
import com.github.ljarka.radarek.core.ui.map.StayArea
import com.github.ljarka.radarek.core.ui.map.StayAreaKind
import com.github.ljarka.radarek.core.ui.map.rememberStayAreas
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val ModesWidth = 168.dp
private val MapTop = 62.dp
private val CrossSize = 18.dp

@Composable
internal fun AreaPickerDialog(chosen: List<String>, onChange: (List<String>) -> Unit, onClose: () -> Unit) =
    PlacesDialog(onClose) { AreaPicker(chosen, onChange, onClose) }

/** Regions and cities to stay in, on a map or as a list. Changes count at once. */
@Composable
internal fun AreaPicker(
    chosen: List<String>,
    onChange: (List<String>) -> Unit,
    onClose: () -> Unit,
    startWithMap: Boolean = true,
    startKind: StayAreaKind = StayAreaKind.REGION,
) = Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    val areas = rememberStayAreas()
    var map by rememberSaveable { mutableStateOf(startWithMap) }
    var kind by rememberSaveable { mutableStateOf(startKind) }
    var tooMany by rememberSaveable { mutableStateOf(false) }
    val toggle: (StayArea) -> Unit = { area ->
        tooMany = area.id !in chosen && chosen.size >= MAX_AREAS
        if (!tooMany) onChange(if (area.id in chosen) chosen - area.id else chosen + area.id)
    }
    Column {
        Row(
            Modifier.fillMaxWidth().padding(end = Dimens.SpaceM),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClose) { Icon(Icons.Filled.Close, stringResource(CoreR.string.close)) }
            Text(stringResource(R.string.stays_where), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            PillTabs(
                listOf(stringResource(R.string.stays_list), stringResource(R.string.stays_on_map)),
                if (map) 1 else 0,
                { map = it == 1 },
                Modifier.width(ModesWidth),
            )
        }
        val kinds: @Composable () -> Unit = {
            PillTabs(
                listOf(stringResource(R.string.stays_region), stringResource(R.string.stays_city)),
                kind.ordinal,
                { kind = StayAreaKind.entries[it] },
                Modifier.padding(Dimens.SpaceM, Dimens.SpaceS),
            )
        }
        if (map) {
            Box(Modifier.weight(1f)) {
                PolandMap(
                    areas.of(kind),
                    stringResource(R.string.stays_map),
                    Modifier.fillMaxSize(),
                    chosen = chosen.toSet(),
                    named = true,
                    zoomable = true,
                    top = MapTop,
                    onTap = toggle,
                )
                kinds()
            }
        } else {
            kinds()
            LazyColumn(Modifier.weight(1f)) {
                items(areas.of(kind), key = { it.id }) { area ->
                    Row(
                        Modifier.fillMaxWidth()
                            .toggleable(area.id in chosen, role = Role.Checkbox, onValueChange = { toggle(area) })
                            .padding(horizontal = Dimens.SpaceM, vertical = CardGap),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(area.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Checkbox(area.id in chosen, onCheckedChange = null)
                    }
                }
            }
        }
        if (!tooMany) {
            Muted(
                stringResource(R.string.stays_many_hint, MAX_AREAS),
                Modifier.padding(Dimens.SpaceM, Dimens.SpaceS),
            )
        }
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Dimens.SpaceM),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        ) {
            chosen.mapNotNull { areas[it] }.forEach { area ->
                InputChip(
                    selected = true,
                    onClick = { toggle(area) },
                    label = { Text(area.name) },
                    trailingIcon = {
                        Icon(
                            Icons.Filled.Close,
                            stringResource(R.string.stays_remove, area.name),
                            Modifier.size(CrossSize),
                        )
                    },
                )
            }
        }
        if (tooMany) {
            Text(
                pluralStringResource(R.plurals.stays_too_many, MAX_AREAS, MAX_AREAS),
                Modifier.padding(horizontal = Dimens.SpaceM),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Button(onClose, Modifier.fillMaxWidth().padding(Dimens.SpaceM, Dimens.SpaceS), enabled = chosen.isNotEmpty()) {
            Text(
                if (chosen.isEmpty()) {
                    stringResource(R.string.stays_pick_area)
                } else {
                    pluralStringResource(R.plurals.stays_done, chosen.size, chosen.size)
                },
            )
        }
    }
}
