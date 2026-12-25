package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.component.RouteEnd

private val MapHeight = 132.dp
private val Around = 40.dp
private val AroundSmall = 24.dp
private val PointSize = 4.dp
private val Glow = 9.dp
private val LineWidth = 2.dp
private val WidestWorld = 9000.dp
private const val GLOW = 0.18f
private const val FAINT = 0.5f

/** How far the line bows out, as a part of its length: like a flight on a globe, and two ways never cover each other. */
private const val BOW = 0.14f

/** One flight, from an airport to an airport. A [strong] one stands out, a [dashed] one is the way back. */
data class Hop(val from: String, val to: String, val strong: Boolean = true, val dashed: Boolean = false)

/** Words over an airport, for example its price. */
data class MapPin(val airport: String, val text: String, val strong: Boolean = false)

/** The way there, and the way back when it uses other airports. */
fun FlightOffer.hops(): List<Hop> = buildList {
    if (isSeparateTickets) {
        ticketsThere.forEach { add(Hop(it.origin, it.destination)) }
        // The same way back is not drawn again.
        ticketsBack.filter { back ->
            ticketsThere.none { it.origin == back.destination && it.destination == back.origin }
        }
            .forEach { add(Hop(it.origin, it.destination, dashed = true)) }
        return@buildList
    }
    add(Hop(origin, destination))
    if (isOpenJaw) add(Hop(returnFrom ?: destination, returnTo ?: origin, dashed = true))
}

/** The connection of [offer] as a line on a small map; nothing when the app does not know where an airport is. */
@Composable
fun RouteMap(offer: FlightOffer, modifier: Modifier = Modifier) {
    val hops = remember(offer) { offer.hops() }
    if (hops.any { Places.point(it.from) == null || Places.point(it.to) == null }) return
    val description = stringResource(R.string.map_route, Places.city(offer.origin), Places.city(offer.destination))
    ConnectionsMap(
        hops,
        description,
        modifier.fillMaxWidth().height(MapHeight).clip(MaterialTheme.shapes.medium),
        around = AroundSmall,
    )
}

/**
 * Connections on a map that fades into [fadeTo] at the bottom, where the text of the screen begins. [top] and [bottom]
 * are covered by other things, so no airport is placed there. [airports] are shown also without a connection. The first [pins] win when there is no room for all.
 */
@Composable
fun ConnectionsMap(
    hops: List<Hop>,
    description: String,
    modifier: Modifier = Modifier,
    pins: List<MapPin> = emptyList(),
    airports: List<String> = emptyList(),
    named: Set<String>? = null,
    around: Dp = Around,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    fadeTo: Color? = null,
) {
    val codes = remember(hops, airports) { (hops.flatMap { listOf(it.from, it.to) } + airports).distinct() }
    val points = remember(codes) { codes.mapNotNull { code -> Places.point(code)?.let { code to it } }.toMap() }
    val context = LocalContext.current
    val paint = mapPaint(RouteEnd.FROM)
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val name = MaterialTheme.typography.labelMedium.copy(color = colors.onSurface)
    val price = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
    Canvas(
        modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .semantics { contentDescription = description },
    ) {
        val view = MapFrame.fit(
            points.values.toList(),
            size,
            around.toPx(),
            WidestWorld.toPx() / WORLD,
            top.toPx(),
            bottom.toPx(),
        )
        drawWorld({ WorldShapes.fine(context) }, { WorldShapes.coarse(context) }, view, emptySet(), paint)
        fun place(code: String) = points[code]?.let { view.toScreen(it.onMap(), size) }
        hops.sortedBy { it.strong }.forEach { hop ->
            val from = place(hop.from) ?: return@forEach
            val to = place(hop.to) ?: return@forEach
            drawHop(from, to, if (hop.strong) paint.accent else paint.accent.copy(alpha = FAINT), hop.dashed)
        }
        val places = points.keys.mapNotNull(::place)
        places.forEach { drawCircle(paint.accent, Glow.toPx(), it, alpha = GLOW) }
        places.forEach { drawAirport(it, chosen = true, PointSize, paint) }
        if (fadeTo != null) drawFade(fadeTo, top.toPx(), bottom.toPx())
        val taken = mutableListOf<Rect>()
        pins.forEach { pin ->
            val at = place(pin.airport) ?: return@forEach
            val background = if (pin.strong) paint.accent else colors.surfaceContainerLow
            val ink = if (pin.strong) colors.onSecondary else colors.onSurface
            drawPin(measurer.measure(pin.text, price.copy(color = ink)), at, background, colors.outlineVariant, taken)
        }
        points.keys.filter { named == null || it in named }.forEach { code ->
            drawName(Places.city(code), place(code) ?: return@forEach, measurer, name, paint.colors.land, taken)
        }
    }
}

private fun DrawScope.drawHop(from: Offset, to: Offset, color: Color, dashed: Boolean) {
    val way = to - from
    val middle = from + way / 2f + Offset(way.y, -way.x) * BOW
    val path = Path().apply {
        moveTo(from.x, from.y)
        quadraticTo(middle.x, middle.y, to.x, to.y)
    }
    val dash = if (dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null
    drawPath(path, color, style = Stroke(LineWidth.toPx(), cap = StrokeCap.Round, pathEffect = dash))
}

/** The map melts into the screen: a little under the buttons at the top, fully at the bottom. */
internal fun DrawScope.drawFade(color: Color, top: Float, bottom: Float) {
    val clear = color.copy(alpha = 0f)
    if (top > 0) drawRect(Brush.verticalGradient(listOf(color.copy(alpha = 0.6f), clear), endY = top))
    if (bottom > 0) {
        val from = size.height - bottom * 1.6f
        drawRect(Brush.verticalGradient(listOf(clear, color), startY = from, endY = size.height))
    }
}

/** Words on a pill above an airport, unless another pill is there already. */
private fun DrawScope.drawPin(
    text: TextLayoutResult,
    at: Offset,
    background: Color,
    border: Color,
    taken: MutableList<Rect>,
) {
    val box = Size(text.size.width + 20.dp.toPx(), text.size.height + 9.dp.toPx())
    val left = (at.x - box.width / 2).coerceIn(0f, size.width - box.width)
    val rect = Rect(Offset(left, at.y - box.height - 11.dp.toPx()), box)
    if (taken.any { it.overlaps(rect) }) return
    taken += rect
    val corner = CornerRadius(box.height / 2)
    drawRoundRect(background, rect.topLeft, box, corner)
    drawRoundRect(border, rect.topLeft, box, corner, style = Stroke(1.dp.toPx()))
    drawText(text, topLeft = Offset(rect.center.x - text.size.width / 2, rect.center.y - text.size.height / 2))
}

/** The name beside its point: on the right, or on the left near the edge or something else. */
private fun DrawScope.drawName(
    name: String,
    at: Offset,
    measurer: TextMeasurer,
    style: TextStyle,
    halo: Color,
    taken: MutableList<Rect>,
) {
    val text = measurer.measure(name, style)
    val box = Size(text.size.width.toFloat(), text.size.height.toFloat())
    val gap = 11.dp.toPx()
    val right = Rect(Offset(at.x + gap, at.y - box.height / 2), box)
    val left = Rect(Offset(at.x - gap - box.width, right.top), box)
    val place = listOf(right, left).firstOrNull { side ->
        side.left >= 0 && side.right <= size.width && taken.none { it.overlaps(side) }
    } ?: return
    taken += place
    drawText(text, halo, place.topLeft, drawStyle = Stroke(3.dp.toPx()))
    drawText(text, topLeft = place.topLeft, drawStyle = Fill)
}
