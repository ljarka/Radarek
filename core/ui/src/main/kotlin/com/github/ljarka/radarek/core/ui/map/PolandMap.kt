package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.ui.component.RouteEnd

/** From the Oder to the Bug and from the Tatras to the sea. */
private val Poland = listOf(GeoPoint(49.0, 14.1), GeoPoint(54.85, 24.15))
private val Around = 10.dp
private val AreaEdge = 1.dp
private val ChosenEdge = 2.dp
private val Finger = 22.dp
private val CityPoint = 5.dp
private val NameWidth = 104.dp
private const val PALE = 0.45f
private const val START_ZOOM = 2.2f
private const val DOUBLE_TAP_ZOOM = 2f
private const val MAX_ZOOM = 10f

/** From this zoom there is room for names beside prices. */
private const val NAMES_FROM = 1.5f

/** So many times bigger than its price a region has to be to have it inside. */
private const val ROOMY = 1.5f

/** Words over an area, for example its lowest price. */
data class AreaPin(val area: String, val text: String, val strong: Boolean = false)

/**
 * Poland with [areas], drawn from shapes shipped with the app, so it works offline. [pins] come first to their places.
 * With [named] the areas have names instead, and [closer] shows only the part of the country around them. A tap on an
 * area, its pin or its name gives the area to [onTap]; [onTapAt] gets every tap instead. With [zoomable] two fingers or
 * a double tap bring the map closer, starting around [startAt], and [towns] are written where there is room.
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
    zoomable: Boolean = false,
    startAt: GeoPoint? = null,
    towns: List<StayArea> = emptyList(),
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    fadeTo: Color? = null,
    onTapAt: ((GeoPoint) -> Unit)? = null,
    onTap: ((StayArea) -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val ink = PolandInk(
        mapPaint(RouteEnd.TO),
        MaterialTheme.colorScheme,
        name = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
        price = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
        measurer = rememberTextMeasurer(),
    )
    val tap by rememberUpdatedState(onTap)
    val tapAt by rememberUpdatedState(onTapAt)
    val written = remember { HashMap<StayArea, Rect>() }
    val start = remember(areas, closer) { if (closer && areas.isNotEmpty()) surroundings(areas) else Poland }
    // Null until someone moves the map.
    var moved by remember { mutableStateOf<MapFrame?>(null) }
    fun whole(size: Size) = with(density) {
        MapFrame.fit(start, size, Around.toPx(), Float.MAX_VALUE, top.toPx(), bottom.toPx())
    }
    fun frame(size: Size) = moved ?: whole(size).let {
        if (startAt == null) it else it.copy(center = startAt.onMap(), scale = it.scale * START_ZOOM)
    }
    val moves = if (!zoomable) {
        Modifier
    } else {
        Modifier.pointerInput(areas) {
            detectTransformGestures { at, pan, zoom, _ ->
                moved = frame(size.toSize()).moved(at, pan, zoom, size.toSize(), whole(size.toSize()).scale)
            }
        }
    }
    val touch = if (onTap == null && onTapAt == null) {
        Modifier
    } else {
        Modifier.pointerInput(areas) {
            detectTapGestures(
                onDoubleTap = if (!zoomable) {
                    null
                } else {
                    { at ->
                        val full = size.toSize()
                        moved = frame(full).moved(at, Offset.Zero, DOUBLE_TAP_ZOOM, full, whole(full).scale)
                    }
                },
            ) { at ->
                val view = frame(size.toSize())
                tapAt?.invoke(geoPoint(view.toMap(at, size.toSize())))
                areaAt(at, view, size.toSize(), areas, written, Finger.toPx())?.let { tap?.invoke(it) }
            }
        }
    }
    Canvas(
        modifier.clipToBounds().graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .semantics { contentDescription = description }.then(moves).then(touch),
    ) {
        val frame = frame(size)
        drawWorld({ WorldShapes.fine(context) }, { WorldShapes.coarse(context) }, frame, emptySet(), ink.paint)
        areas.sortedBy { it.id in chosen }.forEach { drawArea(it, it.id in chosen, frame, ink.paint) }
        if (fadeTo != null) drawFade(fadeTo, top.toPx(), bottom.toPx())
        written.clear()
        val close = zoomable && frame.scale > whole(size).scale * NAMES_FROM
        drawPins(pins, areas, frame, written, ink, withNames = close)
        if (named) drawNames(areas, chosen, frame, written, ink)
        if (close || !named) drawTowns(towns, frame, written.values, ink)
    }
}

private class PolandInk(
    val paint: MapPaint,
    val colors: ColorScheme,
    val name: TextStyle,
    val price: TextStyle,
    val measurer: TextMeasurer,
)

/** Two fingers keep what is under them; the middle of the screen never leaves the country. */
private fun MapFrame.moved(at: Offset, pan: Offset, zoom: Float, size: Size, smallest: Float): MapFrame {
    val scale = (scale * zoom).coerceIn(smallest, smallest * MAX_ZOOM)
    val fixed = toMap(at - pan, size)
    val middle = fixed - (at - Offset(size.width / 2, size.height / 2)) / scale
    val corners = Poland.map { it.onMap() }
    return MapFrame(
        Offset(
            middle.x.coerceIn(corners.minOf { it.x }, corners.maxOf { it.x }),
            middle.y.coerceIn(corners.minOf { it.y }, corners.maxOf { it.y }),
        ),
        scale,
    )
}

/** What is under the finger: first words, then land, then whatever is very near. */
private fun areaAt(
    at: Offset,
    view: MapFrame,
    size: Size,
    areas: List<StayArea>,
    written: Map<StayArea, Rect>,
    reach: Float,
): StayArea? {
    val point = view.toMap(at, size)
    return written.entries.firstOrNull { it.value.contains(at) }?.key
        ?: areas.firstOrNull { point in it.land }
        ?: areas.map { it to (view.toScreen(it.middle.onMap(), size) - at).getDistance() }
            .filter { it.second <= reach }.minByOrNull { it.second }?.first
}

private fun DrawScope.drawPins(
    pins: List<AreaPin>,
    areas: List<StayArea>,
    frame: MapFrame,
    written: MutableMap<StayArea, Rect>,
    ink: PolandInk,
    withNames: Boolean,
) {
    val lands = areas.associateWith { frame.toScreen(it.land.bounds, size) }
    pins.forEach { pin ->
        val area = areas.find { it.id == pin.area } ?: return@forEach
        val land = lands.getValue(area)
        // Zoomed in, a region that is out of sight must not leave its price at the edge.
        if (!land.overlaps(Rect(Offset.Zero, size))) return@forEach
        val color = if (pin.strong) ink.colors.onSecondary else ink.colors.onSurface
        val words = if (withNames) "${area.name}, ${pin.text}" else pin.text
        val text = ink.measurer.measure(words, ink.price.copy(color = color))
        val box = Size(text.size.width + 16.dp.toPx(), text.size.height + 8.dp.toPx())
        val middle = keptInside(frame.toScreen(area.middle.onMap(), size).boxOf(box))
        // A small region keeps its shape in sight, with the price beside it.
        val roomy = land.width > box.width * ROOMY && land.height > box.height * ROOMY
        fun free(spot: Rect) = written.values.none { it.overlaps(spot) }
        val spot = middle.takeIf { roomy && free(it) }
            ?: (besideSpots(land, box).map { keptInside(it) } + middle).filter(::free).minByOrNull { spot ->
                lands.values.sumOf { spot.shared(it).toDouble() }
            } ?: return@forEach
        written[area] = spot
        drawPill(
            text,
            spot,
            if (pin.strong) ink.paint.accent else ink.colors.surfaceContainerLow,
            ink.colors.outlineVariant,
        )
    }
}

private fun DrawScope.besideSpots(land: Rect, box: Size): List<Rect> {
    val gap = 2.dp.toPx()
    val down = land.bottom + gap + box.height / 2
    val up = land.top - gap - box.height / 2
    val center = land.center
    return listOf(
        Offset(center.x, down),
        Offset(center.x, up),
        Offset(land.left - gap - box.width / 2, center.y),
        Offset(land.right + gap + box.width / 2, center.y),
        Offset(land.left, down),
        Offset(land.right, down),
        Offset(land.left, up),
        Offset(land.right, up),
    ).map { it.boxOf(box) }
}

private fun DrawScope.drawNames(
    areas: List<StayArea>,
    chosen: Set<String>,
    frame: MapFrame,
    written: MutableMap<StayArea, Rect>,
    ink: PolandInk,
) {
    // No name covers the point of another city.
    val points = areas.filter { it.kind == StayAreaKind.CITY }.map {
        Rect(frame.toScreen(it.middle.onMap(), size), CityPoint.toPx())
    }
    val screen = Rect(Offset.Zero, size)
    areas.sortedByDescending { it.id in chosen }.forEach { area ->
        if (!frame.toScreen(area.land.bounds, size).overlaps(screen)) return@forEach
        val style = if (area.id in chosen) ink.name.copy(fontWeight = FontWeight.Bold) else ink.name
        val text = ink.measurer.measure(
            area.name,
            style.copy(color = ink.colors.onSurface),
            constraints = Constraints(maxWidth = NameWidth.roundToPx()),
        )
        val box = Size(text.size.width.toFloat(), text.size.height.toFloat())
        val spot = freeSpot(frame.toScreen(area.middle.onMap(), size), box, written.values + points) ?: return@forEach
        written[area] = spot
        drawText(text, ink.paint.colors.land, spot.topLeft, drawStyle = Stroke(3.dp.toPx()))
        drawText(text, topLeft = spot.topLeft, drawStyle = Fill)
    }
}

/** Only to know where one is, so they give way to everything else. */
private fun DrawScope.drawTowns(towns: List<StayArea>, frame: MapFrame, written: Collection<Rect>, ink: PolandInk) {
    val taken = written.toMutableList()
    val screen = Rect(Offset.Zero, size)
    val color = ink.colors.onSurfaceVariant
    towns.forEach { town ->
        val at = frame.toScreen(town.middle.onMap(), size)
        val text = ink.measurer.measure(town.name, ink.name.copy(color = color))
        val spot = Rect(
            at + Offset(6.dp.toPx(), -text.size.height / 2f),
            Size(text.size.width.toFloat(), text.size.height.toFloat()),
        )
        val whole = Rect(at.x - 3.dp.toPx(), spot.top, spot.right, spot.bottom)
        if (!screen.contains(at) || spot.right > size.width || taken.any { it.overlaps(whole) }) return@forEach
        taken += whole
        drawCircle(color, 2.dp.toPx(), at)
        drawText(text, topLeft = spot.topLeft)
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

private fun MapFrame.toScreen(land: Rect, size: Size) =
    Rect(toScreen(land.topLeft, size), toScreen(land.bottomRight, size))

private fun Offset.boxOf(box: Size) = Rect(Offset(x - box.width / 2, y - box.height / 2), box)

private fun Rect.shared(other: Rect): Float = if (overlaps(other)) intersect(other).let { it.width * it.height } else 0f

private fun DrawScope.keptInside(spot: Rect): Rect {
    val edge = 4.dp.toPx()
    return Rect(
        Offset(
            spot.left.coerceIn(edge, maxOf(edge, size.width - spot.width - edge)),
            spot.top.coerceIn(edge, maxOf(edge, size.height - spot.height - edge)),
        ),
        spot.size,
    )
}

/** The middle of [at], or a place beside it where nothing is written yet. Null when there is none. */
private fun DrawScope.freeSpot(at: Offset, box: Size, taken: Collection<Rect>): Rect? {
    val high = box.height
    val wide = box.width * 0.6f
    val moves = listOf(
        Offset.Zero, Offset(0f, high), Offset(0f, -high), Offset(wide, 0f), Offset(-wide, 0f),
        Offset(wide, high), Offset(-wide, high), Offset(wide, -high), Offset(-wide, -high),
        Offset(-wide, high / 2), Offset(wide, high / 2), Offset(-2 * wide, 0f), Offset(2 * wide, 0f),
        Offset(-2 * wide, high / 2), Offset(0f, 2 * high),
    )
    return moves.map { move -> keptInside((at + move).boxOf(box)) }
        .firstOrNull { spot -> taken.none { it.overlaps(spot) } }
}

internal fun DrawScope.drawPill(text: TextLayoutResult, box: Rect, background: Color, border: Color) {
    val corner = CornerRadius(box.height / 2)
    drawRoundRect(background, box.topLeft, box.size, corner)
    drawRoundRect(border, box.topLeft, box.size, corner, style = Stroke(1.dp.toPx()))
    drawText(text, topLeft = Offset(box.center.x - text.size.width / 2, box.center.y - text.size.height / 2))
}
