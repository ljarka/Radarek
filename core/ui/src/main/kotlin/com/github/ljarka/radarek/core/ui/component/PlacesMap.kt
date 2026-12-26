package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.PlacesChoice
import com.github.ljarka.radarek.core.model.RegionKind
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.map.BigMap
import com.github.ljarka.radarek.core.ui.map.MapAirport
import com.github.ljarka.radarek.core.ui.map.MapLabel
import com.github.ljarka.radarek.core.ui.map.MapLevel
import com.github.ljarka.radarek.core.ui.map.MapMoves
import com.github.ljarka.radarek.core.ui.map.MapNames
import com.github.ljarka.radarek.core.ui.map.MapShown
import com.github.ljarka.radarek.core.ui.map.WorldShapes
import com.github.ljarka.radarek.core.ui.map.chosenZones
import com.github.ljarka.radarek.core.ui.map.geoPoint
import com.github.ljarka.radarek.core.ui.theme.Dimens

/** Europe, from Lisbon to Istanbul and from Malta to Oslo: where most cheap flights go. */
private val Europe = listOf(GeoPoint(35.0, -10.0), GeoPoint(61.0, 30.0))
private val MapShadow = 2.dp

/** Choosing places by tapping the map: the level says if a tap means a continent or one airport. */
@Composable
internal fun PlacesMap(
    choice: PlacesChoice,
    end: RouteEnd,
    home: List<String>,
    onToggle: (AirportGroup) -> Unit,
    modifier: Modifier = Modifier,
    startLevel: MapLevel = if (end == RouteEnd.FROM) MapLevel.AIRPORT else MapLevel.COUNTRY,
) {
    var level by rememberSaveable { mutableStateOf(startLevel) }
    val shapes = WorldShapes.fine(LocalContext.current)
    val moves = remember { MapMoves() }
    // Where the map opens; later it stays where the user moved it.
    val start = remember {
        choice.airports.ifEmpty {
            if (end ==
                RouteEnd.FROM
            ) {
                home
            } else {
                emptyList()
            }
        }.mapNotNull(Places::point).ifEmpty { Europe }
    }
    Box(modifier.fillMaxSize()) {
        BigMap(
            shown = remember(choice, level) { shown(choice, level, end, shapes) },
            start = start,
            moves = moves,
            onTap = { at, reach ->
                level.pick(at, reach, shapes)?.let(onToggle)
            },
            modifier = Modifier.fillMaxSize(),
        )
        Column(
            Modifier.align(Alignment.TopCenter).padding(Dimens.SpaceS),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        ) {
            Levels(level) {
                level = it
                if (it == MapLevel.CONTINENT) moves.wholeWorld()
            }
            Counter(choice)
        }
        ZoomButtons(moves, Modifier.align(Alignment.BottomEnd).padding(Dimens.SpaceM))
        Text(
            if (moves.simplified) {
                stringResource(R.string.connection_map)
            } else {
                // Required by the authors of the map; names are not translated.
                "OpenFreeMap © OpenMapTiles Data from OpenStreetMap"
            },
            Modifier.align(Alignment.BottomStart).padding(Dimens.SpaceXs),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun shown(choice: PlacesChoice, level: MapLevel, end: RouteEnd, shapes: WorldShapes): MapShown {
    val chosen = choice.airports.toSet()
    // On the other levels only what is chosen: hundreds of dots would hide the countries.
    val airports = if (level == MapLevel.AIRPORT) Places.airports else choice.airports
    val groups = when (level.kind) {
        RegionKind.REGION, RegionKind.CONTINENT -> Regions.onMap.getValue(level.kind)

        // The map has its own names of countries, and airports are named one by one.
        else -> emptyList()
    }
    return MapShown(
        level = level,
        zones = chosenZones(choice.covered),
        airports = airports.mapNotNull { code ->
            Places.point(code)?.let { MapAirport(code, Places.city(code), it, code in chosen) }
        },
        labels = groups.mapNotNull { group -> shapes.markOf(group)?.let { MapLabel(group.name, geoPoint(it)) } },
        names = when (level) {
            MapLevel.CONTINENT, MapLevel.REGION -> MapNames.NONE
            MapLevel.COUNTRY -> MapNames.ALL
            MapLevel.AIRPORT -> MapNames.COUNTRIES
        },
        end = end,
    )
}

/** How many airports are chosen, and of how many where a search has a limit. */
@Composable
private fun Counter(choice: PlacesChoice) = Surface(
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerLowest,
    border = BorderStroke(Dimens.Hairline, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = MapShadow,
) {
    val count = choice.airports.size
    Text(
        when {
            choice.limit < Int.MAX_VALUE -> stringResource(R.string.map_count_of, count, choice.limit)
            count == 0 -> stringResource(R.string.places_anywhere)
            else -> stringResource(R.string.map_count, count)
        },
        Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceXs),
        style = MaterialTheme.typography.labelLarge,
    )
}

@Composable
private fun Levels(chosen: MapLevel, onChoose: (MapLevel) -> Unit) {
    val colors = SegmentedButtonDefaults.colors(
        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        activeContainerColor = MaterialTheme.colorScheme.primary,
        activeContentColor = MaterialTheme.colorScheme.onPrimary,
    )
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        MapLevel.entries.forEachIndexed { index, level ->
            SegmentedButton(
                selected = level == chosen,
                onClick = { onChoose(level) },
                shape = SegmentedButtonDefaults.itemShape(index, MapLevel.entries.size),
                colors = colors,
                icon = {},
            ) {
                Text(
                    stringResource(level.title),
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ZoomButtons(moves: MapMoves, modifier: Modifier) {
    Surface(
        modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(Dimens.Hairline, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = MapShadow,
    ) {
        Column {
            IconButton(onClick = moves::zoomIn) {
                Icon(Icons.Filled.Add, stringResource(R.string.map_zoom_in))
            }
            IconButton(onClick = moves::zoomOut) {
                Icon(painterResource(R.drawable.ic_minus), stringResource(R.string.map_zoom_out))
            }
        }
    }
}
