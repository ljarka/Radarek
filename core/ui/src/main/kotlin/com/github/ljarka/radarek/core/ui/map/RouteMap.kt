package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.component.RouteEnd

private val MapHeight = 120.dp
private val Around = 24.dp
private val PointSize = 4.dp
private val LineWidth = 2.dp
private val WidestWorld = 9000.dp

/** How far the line bows out, as a part of its length: like a flight on a globe, and two ways never cover each other. */
private const val BOW = 0.14f

/** One flight, from an airport to an airport. */
internal data class Hop(val from: String, val to: String)

/** The way there, and the way back when it uses other airports. */
internal fun FlightOffer.hops(): List<Hop> = buildList {
    add(Hop(origin, destination))
    if (isOpenJaw) add(Hop(returnFrom ?: destination, returnTo ?: origin))
}

/** The connection of [offer] as a line on the map; nothing when the app does not know where an airport is. */
@Composable
fun RouteMap(offer: FlightOffer, modifier: Modifier = Modifier) {
    val hops = remember(offer) { offer.hops() }
    val codes = hops.flatMap { listOf(it.from, it.to) }.distinct()
    val points = remember(codes) {
        codes.mapNotNull { code -> Places.point(code)?.let { code to it } }.toMap()
    }
    if (points.size < codes.size) return
    val context = LocalContext.current
    val paint = mapPaint(RouteEnd.FROM)
    val there = RouteEnd.FROM.color()
    val back = RouteEnd.TO.color()
    val measurer = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelMedium.copy(
        color = MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Bold,
    )
    val description = stringResource(R.string.map_route, Places.city(offer.origin), Places.city(offer.destination))
    Canvas(
        modifier.fillMaxWidth().height(MapHeight).clip(MaterialTheme.shapes.medium)
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .semantics { contentDescription = description },
    ) {
        val view = MapFrame.fit(points.values.toList(), size, Around.toPx(), WidestWorld.toPx() / WORLD)
        drawWorld({ WorldShapes.fine(context) }, { WorldShapes.coarse(context) }, view, emptySet(), paint)
        fun place(code: String) = view.toScreen(points.getValue(code).onMap(), size)
        hops.forEachIndexed { index, hop ->
            drawHop(place(hop.from), place(hop.to), if (index == 0) there else back, dashed = index > 0)
        }
        points.keys.forEach { code ->
            val isStart = code == offer.origin || code == offer.returnTo
            drawAirport(place(code), chosen = true, PointSize, paint.with(if (isStart) there else back))
        }
        val taken = mutableListOf<Offset>()
        points.keys.forEach { code -> drawCode(code, place(code), measurer, label, paint.ring, taken) }
    }
}

private fun MapPaint.with(accent: Color) = MapPaint(colors, chosenLand, accent, ring)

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

/** The code beside its point: on the right, or on the left near the edge or another code. */
private fun DrawScope.drawCode(
    code: String,
    at: Offset,
    measurer: TextMeasurer,
    style: TextStyle,
    halo: Color,
    taken: MutableList<Offset>,
) {
    val text = measurer.measure(code, style)
    val textSize = Size(text.size.width.toFloat(), text.size.height.toFloat())
    val gap = 8.dp.toPx()
    val right = Offset(at.x + gap, at.y - textSize.height / 2)
    val left = Offset(at.x - gap - textSize.width, right.y)
    val crowded = taken.any {
        kotlin.math.abs(it.x - right.x) < textSize.width && kotlin.math.abs(it.y - right.y) < textSize.height
    }
    val place = if (crowded || right.x + textSize.width > size.width) left else right
    taken += place
    drawText(text, halo, place, drawStyle = Stroke(3.dp.toPx()))
    drawText(text, topLeft = place, drawStyle = Fill)
}
