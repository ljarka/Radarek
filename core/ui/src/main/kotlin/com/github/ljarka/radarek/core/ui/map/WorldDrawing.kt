package com.github.ljarka.radarek.core.ui.map

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import com.github.ljarka.radarek.core.ui.theme.LocalMapColors
import com.github.ljarka.radarek.core.ui.theme.MapColors

/** Closer than this many dp for the whole width of the world, the detailed shapes are needed. */
private val CoarseUpTo = 1000.dp
private val ThinBorder = 0.7.dp
private val ChosenBorder = 1.2.dp

internal class MapPaint(
    val colors: MapColors,
    val chosenLand: Color,
    val accent: Color,
    val ring: Color,
    /** Around what one tap chooses. */
    val edge: Color,
)

@Composable
@ReadOnlyComposable
internal fun mapPaint(end: RouteEnd): MapPaint {
    val colors = LocalMapColors.current
    return MapPaint(
        colors = colors,
        chosenLand = colors.chosen,
        accent = end.color(),
        ring = MaterialTheme.colorScheme.surfaceContainerLow,
        edge = MaterialTheme.colorScheme.outline,
    )
}

/** Zones with every airport chosen. */
internal fun chosenZones(selected: Collection<String>): Set<String> {
    val chosen = selected.toSet()
    return Regions.zones.filterValues { it.isNotEmpty() && chosen.containsAll(it) }.keys
}

internal fun DrawScope.drawWorld(
    fine: () -> WorldShapes,
    coarse: () -> WorldShapes,
    view: MapFrame,
    chosen: Set<String>,
    paint: MapPaint,
) {
    drawRect(paint.colors.sea)
    val shapes = if (view.scale * WORLD < CoarseUpTo.toPx()) coarse() else fine()
    val visible = view.visible(size)
    val (marked, plain) = shapes.lands.filter { it.bounds.overlaps(visible) }.partition { it.zone in chosen }
    val origin = view.toScreen(Offset.Zero, size)
    withTransform({
        translate(origin.x, origin.y)
        scale(view.scale, view.scale, Offset.Zero)
    }) {
        val border = Stroke(ThinBorder.toPx() / view.scale, join = StrokeJoin.Round)
        plain.forEach { land ->
            drawPath(land.path, if (land.zone == null) paint.colors.otherLand else paint.colors.land)
            drawPath(land.path, paint.colors.border, style = border)
        }
        val strong = Stroke(ChosenBorder.toPx() / view.scale, join = StrokeJoin.Round)
        marked.forEach { land ->
            drawPath(land.path, paint.chosenLand)
            drawPath(land.path, paint.accent, style = strong)
        }
    }
}

internal fun DrawScope.drawAirport(at: Offset, chosen: Boolean, radius: Dp, paint: MapPaint) {
    val r = radius.toPx()
    val rim = r / 3
    drawCircle(if (chosen) paint.ring else paint.accent, r + rim, at)
    drawCircle(if (chosen) paint.accent else paint.ring, r, at)
}
