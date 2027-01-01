package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.ui.component.RouteEnd

/** From the Oder to the Bug and from the Tatras to the sea. */
private val Poland = listOf(GeoPoint(49.0, 14.1), GeoPoint(54.85, 24.15))
private val Around = 10.dp
private val AreaEdge = 1.dp
private val ChosenEdge = 2.dp
private val Finger = 22.dp
private val CityPoint = 5.dp
private const val PALE = 0.45f

/** Words over an area, for example its lowest price. */
data class AreaPin(val area: String, val text: String, val strong: Boolean = false)

/**
 * Poland with [areas], drawn from shapes shipped with the app, so it works offline. [pins] come first to their places.
 * With [named] the areas have names instead, and [closer] shows only the part of the country around them. A tap on an area, its pin or its name gives the area.
 */
@Composable
fun PolandMap(
    areas: List<StayArea>,
    description: String,
    modifier: Modifier = Modifier,
    chosen: Set<String> = emptySet(),
    pins: List<AreaPin> = emptyList(),
    named: Boolean = false,
    closer: Boolean = false,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    fadeTo: Color? = null,
    onTap: ((StayArea) -> Unit)? = null,
) {
    val context = LocalContext.current
    val paint = mapPaint(RouteEnd.TO)
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val name = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface, fontWeight = FontWeight.Medium)
    val price = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val tap by rememberUpdatedState(onTap)
    val places = HashMap<StayArea, Rect>()
    val start = remember(areas, closer) { if (closer && areas.isNotEmpty()) surroundings(areas) else Poland }
    fun view(size: Size, density: Float) =
        MapFrame.fit(start, size, Around.value * density, Float.MAX_VALUE, top.value * density, bottom.value * density)
    val touch = if (onTap == null) {
        Modifier
    } else {
        Modifier.pointerInput(areas) {
            detectTapGestures { at ->
                val area = places.entries.firstOrNull { it.value.contains(at) }?.key
                    ?: view(Size(size.width.toFloat(), size.height.toFloat()), density).let { frame ->
                        val full = Size(size.width.toFloat(), size.height.toFloat())
                        val point = frame.toMap(at, full)
                        areas.firstOrNull { point in it.land } ?: areas
                            .map { it to (frame.toScreen(it.middle.onMap(), full) - at).getDistance() }
                            .filter { it.second <= Finger.toPx() }.minByOrNull { it.second }?.first
                    }
                area?.let { tap?.invoke(it) }
            }
        }
    }
    Canvas(
        modifier.clipToBounds().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .semantics { contentDescription = description }.then(touch),
    ) {
        val frame = view(size, density)
        drawWorld({ WorldShapes.fine(context) }, { WorldShapes.coarse(context) }, frame, emptySet(), paint)
        areas.sortedBy { it.id in chosen }.forEach { drawArea(it, it.id in chosen, frame, paint) }
        if (fadeTo != null) drawFade(fadeTo, top.toPx(), bottom.toPx())
        places.clear()
        pins.forEach { pin ->
            val area = areas.find { it.id == pin.area } ?: return@forEach
            val ink = if (pin.strong) colors.onSecondary else colors.onSurface
            val text = measurer.measure(pin.text, price.copy(color = ink))
            val box = Size(text.size.width + 16.dp.toPx(), text.size.height + 8.dp.toPx())
            val spot = freeSpot(frame.toScreen(area.middle.onMap(), size), box, places.values) ?: return@forEach
            places[area] = spot
            drawPill(text, spot, if (pin.strong) paint.accent else colors.surfaceContainerLow, colors.outlineVariant)
        }
        if (named) {
            // No name covers the point of another city.
            val points = areas.filter { it.kind == StayAreaKind.CITY }.map {
                Rect(frame.toScreen(it.middle.onMap(), size), CityPoint.toPx())
            }
            areas.sortedByDescending { it.id in chosen }.forEach { area ->
                val strong = area.id in chosen
                val style = if (strong) name.copy(fontWeight = FontWeight.Bold) else name
                val text = measurer.measure(area.name, style)
                val box = Size(text.size.width.toFloat(), text.size.height.toFloat())
                val middle = frame.toScreen(area.middle.onMap(), size)
                val spot = freeSpot(middle, box, places.values + points) ?: return@forEach
                places[area] = spot
                drawText(text, paint.colors.land, spot.topLeft, drawStyle = Stroke(3.dp.toPx()))
                drawText(text, topLeft = spot.topLeft, drawStyle = Fill)
            }
        }
    }
}

internal fun DrawScope.drawArea(area: StayArea, chosen: Boolean, frame: MapFrame, paint: MapPaint) {
    if (area.kind == StayAreaKind.CITY) {
        drawAirport(frame.toScreen(area.middle.onMap(), size), chosen, CityPoint, paint)
        return
    }
    val origin = frame.toScreen(Offset.Zero, size)
    withTransform({
        translate(origin.x, origin.y)
        scale(frame.scale, frame.scale, Offset.Zero)
    }) {
        val line = (if (chosen) ChosenEdge else AreaEdge).toPx() / frame.scale
        drawPath(area.land.path, paint.chosenLand, alpha = if (chosen) 1f else PALE)
        drawPath(
            area.land.path,
            paint.accent,
            alpha = if (chosen) 1f else 0.6f,
            style = Stroke(line, join = StrokeJoin.Round),
        )
    }
}

private const val AROUND_LAT = 0.9
private const val AROUND_LON = 2.2

/** Enough land around [areas] to tell where in the country they are. */
private fun surroundings(areas: List<StayArea>): List<GeoPoint> = areas.flatMap { area ->
    val middle = area.middle
    area.corners + GeoPoint(middle.lat - AROUND_LAT, middle.lon - AROUND_LON) +
        GeoPoint(middle.lat + AROUND_LAT, middle.lon + AROUND_LON)
}

/** The middle of [at], or a place beside it where nothing is written yet. Null when there is none. */
private fun DrawScope.freeSpot(at: Offset, box: Size, taken: Collection<Rect>): Rect? {
    val high = box.height
    val wide = box.width * 0.6f
    val moves = listOf(
        Offset.Zero, Offset(0f, high), Offset(0f, -high), Offset(wide, 0f), Offset(-wide, 0f),
        Offset(wide, high), Offset(-wide, high), Offset(wide, -high), Offset(-wide, -high),
    )
    return moves.map { move ->
        val middle = at + move
        Rect(
            Offset(
                (middle.x - box.width / 2).coerceIn(4.dp.toPx(), size.width - box.width - 4.dp.toPx()),
                (middle.y - box.height / 2).coerceIn(4.dp.toPx(), size.height - box.height - 4.dp.toPx()),
            ),
            box,
        )
    }.firstOrNull { spot -> taken.none { it.overlaps(spot) } }
}

internal fun DrawScope.drawPill(text: TextLayoutResult, box: Rect, background: Color, border: Color) {
    val corner = CornerRadius(box.height / 2)
    drawRoundRect(background, box.topLeft, box.size, corner)
    drawRoundRect(border, box.topLeft, box.size, corner, style = Stroke(1.dp.toPx()))
    drawText(text, topLeft = Offset(box.center.x - text.size.width / 2, box.center.y - text.size.height / 2))
}
