package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.TravelWarnings
import com.github.ljarka.radarek.core.model.TypicalWeather
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.component.WarningPill
import com.github.ljarka.radarek.core.ui.component.WeatherPill
import com.github.ljarka.radarek.core.ui.component.glass
import com.github.ljarka.radarek.core.ui.component.hairline
import com.github.ljarka.radarek.core.ui.component.warningText
import com.github.ljarka.radarek.core.ui.component.weatherText
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val MapHeight = 200.dp
private val Around = 40.dp
private val TextSpace = 72.dp
private val PointSize = 4.dp
private val Glow = 9.dp
private val IconSize = 42.dp
private const val GLOW = 0.18f

/** No closer than this, so that a single airport still shows the country around it. */
private val WidestWorld = 7000.dp

/** One end of the trip as a map with the choice written over it. A tap opens everything there is to choose from. */
@Composable
internal fun MiniMap(
    selected: List<String>,
    end: RouteEnd,
    text: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    weather: List<TypicalWeather> = emptyList(),
) {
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
    val warnings = remember(selected) { TravelWarnings.of(selected) }
    val expected = (weather.map { weatherText(it) } + warnings.map { warningText(it) }).ifEmpty { null }?.joinToString()
    val description = listOfNotNull(stringResource(R.string.map_open, title, shown), expected).joinToString(" ")
    val fade = MaterialTheme.colorScheme.surfaceContainerLow
    Surface(
        onClick = onOpen,
        modifier = modifier.fillMaxWidth().height(MapHeight).semantics { contentDescription = description },
        shape = MaterialTheme.shapes.large,
        border = hairline(),
    ) {
        Box {
            // Its own layer: scrolling the form moves a ready picture instead of drawing every coast again.
            Canvas(Modifier.fillMaxSize().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
                val closest = WidestWorld.toPx() / WORLD
                val view = MapFrame.fit(points, size, Around.toPx(), closest, bottom = TextSpace.toPx())
                drawWorld({ WorldShapes.fine(context) }, { WorldShapes.coarse(context) }, view, chosen, paint)
                val places = points.map { view.toScreen(it.onMap(), size) }
                places.forEach { drawCircle(paint.accent, Glow.toPx(), it, alpha = GLOW) }
                places.forEach { drawAirport(it, chosen = true, PointSize, paint) }
                drawFade(fade, top = 0f, bottom = TextSpace.toPx())
            }
            Column(
                Modifier.align(Alignment.TopEnd).padding(12.dp).clearAndSetSemantics {},
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                if (weather.isNotEmpty()) WeatherPill(weather)
                if (warnings.isNotEmpty()) WarningPill(warnings)
            }
            Row(
                Modifier.align(Alignment.BottomStart).padding(Dimens.SpaceM).clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(Modifier.size(IconSize), CircleShape, glass(), border = hairline()) {
                    Icon(painterResource(end.icon), null, Modifier.padding(10.dp), end.color())
                }
                Column {
                    Text(
                        title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
