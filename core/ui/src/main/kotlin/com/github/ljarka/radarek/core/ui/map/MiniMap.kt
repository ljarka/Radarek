package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val MapHeight = 148.dp
private val Around = 28.dp
private val PointSize = 3.5.dp
private val ExpandSize = 32.dp

/** No closer than this, so that a single airport still shows the country around it. */
private val WidestWorld = 7000.dp

/** The chosen airports on a small map, or the whole world when there are none. A tap opens the big one. */
@Composable
internal fun MiniMap(selected: List<String>, end: RouteEnd, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val paint = mapPaint(end)
    val points = remember(selected) { selected.mapNotNull(Places::point) }
    val chosen = remember(selected) { chosenZones(selected) }
    val title = stringResource(end.title)
    val shown = if (selected.isEmpty()) {
        stringResource(R.string.map_world)
    } else {
        pluralStringResource(R.plurals.places_airports, selected.size, selected.size)
    }
    val description = stringResource(R.string.map_open, title, shown)
    Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth().height(MapHeight).semantics { contentDescription = description },
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(Dimens.Hairline, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box {
            // Its own layer: scrolling the form moves a ready picture instead of drawing every coast again.
            Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
                val view = MapFrame.fit(points, size, Around.toPx(), WidestWorld.toPx() / WORLD)
                drawWorld({ WorldShapes.fine(context) }, { WorldShapes.coarse(context) }, view, chosen, paint)
                points.forEach { drawAirport(view.toScreen(it.onMap(), size), chosen = true, PointSize, paint) }
            }
            Surface(
                Modifier.align(Alignment.BottomEnd).padding(Dimens.SpaceS).size(ExpandSize).clearAndSetSemantics {},
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(Dimens.Hairline, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Icon(
                    painterResource(R.drawable.ic_expand),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(Dimens.SpaceS),
                )
            }
        }
    }
}
