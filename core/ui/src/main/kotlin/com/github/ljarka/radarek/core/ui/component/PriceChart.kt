package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.shortDayText
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private val ChartHeight = 220.dp

/**
 * Price over time, with the median and the alert threshold as labelled dashed lines. Touch and drag
 * to read single prices. [points] are ordered by time. With [until] the axis goes on, for days not yet checked.
 */
@Composable
fun PriceChart(
    points: List<PricePoint>,
    median: Double?,
    threshold: Double?,
    modifier: Modifier = Modifier,
    until: Instant? = null,
) {
    val colors = MaterialTheme.colorScheme
    val ink = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val patch = colors.surfaceContainerLow
    val thresholdLabel = stringResource(R.string.chart_threshold)
    val usualLabel = median?.let { stringResource(R.string.chart_usual, priceText(it)) }
    val description = stringResource(
        R.string.chart_description,
        points.size,
        points.minOfOrNull { it.pricePln }?.let(::priceText).orEmpty(),
        points.lastOrNull()?.pricePln?.let(::priceText).orEmpty(),
    )
    var touchX by remember(points) { mutableStateOf<Float?>(null) }
    Canvas(
        modifier.fillMaxWidth().height(ChartHeight)
            .semantics { contentDescription = description }
            .pointerInput(points) {
                awaitEachGesture {
                    touchX = awaitFirstDown(requireUnconsumed = false).position.x
                    do {
                        val event = awaitPointerEvent()
                        touchX = event.changes.first().position.x
                    } while (event.changes.any { it.pressed })
                    touchX = null
                }
            },
    ) {
        if (points.isEmpty()) return@Canvas
        val scale =
            ChartScale(points, listOfNotNull(median, threshold), size, 14.dp.toPx(), 28.dp.toPx(), 52.dp.toPx(), until)
        drawPriceAxis(scale, colors.outlineVariant, measurer, ink)
        drawAxisLabels(points, scale, until, measurer, ink)
        drawPrices(points, scale, colors.secondary)
        val placer = LabelPlacer(
            points.map { Offset(scale.x(it), scale.y(it.pricePln)) },
            Size(scale.right, size.height),
            4.dp.toPx(),
        )
        listOfNotNull(
            median?.let { Reference(usualLabel.orEmpty(), scale.y(it), colors.onSurfaceVariant) },
            threshold?.let { Reference("$thresholdLabel ${priceText(it)}", scale.y(it), colors.error) },
        ).also { lines -> placer.avoid(lines.map { it.y }) }
            .forEach { drawReference(it, scale.right, placer, patch, measurer, ink) }
        val selected = touchX?.let { x -> points.minBy { abs(scale.x(it) - x) } }
        val marked = selected ?: points.last()
        val center = Offset(scale.x(marked), scale.y(marked.pricePln))
        if (selected !=
            null
        ) {
            drawLine(colors.outline, Offset(center.x, 0f), Offset(center.x, scale.bottom), 1.dp.toPx())
        }
        drawCircle(patch, 7.dp.toPx(), center)
        drawCircle(colors.secondary, 5.dp.toPx(), center)
        if (selected != null) {
            val bubble = ink.copy(color = colors.inverseOnSurface)
            drawBubble(
                "${priceText(selected.pricePln)}  ${momentText(selected.at)}",
                center,
                measurer,
                bubble,
                colors.inverseSurface,
            )
        }
    }
}

/** Maps time and price to pixels. The price axis does not start at zero: small moves are what matters here. */
private class ChartScale(
    points: List<PricePoint>,
    references: List<Double>,
    size: Size,
    top: Float,
    bottomSpace: Float,
    rightSpace: Float,
    until: Instant?,
) {
    private val start = points.first().at.toEpochMilli()
    private val end = maxOf(points.last().at, until ?: Instant.MIN).toEpochMilli()
    private val span = (end - start).coerceAtLeast(1)
    private val single = end == start
    private val prices = points.map { it.pricePln } + references
    private val step = niceStep(prices.max() - prices.min())
    private val low = floor(prices.min() / step) * step
    private val high = maxOf(ceil(prices.max() / step), floor(prices.min() / step) + 2) * step
    val ticks: List<Double> = generateSequence(low) { it + step }.takeWhile { it <= high }.toList()
    val right = size.width - rightSpace
    private val side = 8f
    private val width = right - 2 * side
    private val top = top
    val bottom = size.height - bottomSpace

    fun x(point: PricePoint): Float =
        if (single) side + width / 2 else side + width * ((point.at.toEpochMilli() - start).toFloat() / span)

    fun y(price: Double): Float = (bottom - (bottom - top) * ((price - low) / (high - low))).toFloat()
}

/** A round step that gives two to five lines for this difference of prices. */
private fun niceStep(difference: Double): Double = STEPS.firstOrNull { difference / it <= MOST_STEPS } ?: STEPS.last()

private val STEPS = listOf(10.0, 20.0, 50.0, 100.0, 200.0, 500.0, 1_000.0, 2_000.0, 5_000.0)
private const val MOST_STEPS = 3

private fun DrawScope.drawPriceAxis(scale: ChartScale, line: Color, measurer: TextMeasurer, style: TextStyle) {
    scale.ticks.forEach { price ->
        val y = scale.y(price)
        drawLine(line, Offset(0f, y), Offset(scale.right, y), 1.dp.toPx())
        val text = measurer.measure(priceText(price), style)
        drawText(text, topLeft = Offset(size.width - text.size.width, y - text.size.height / 2))
    }
}

private fun DrawScope.drawPrices(points: List<PricePoint>, scale: ChartScale, color: Color) {
    if (points.size < 2) return
    val line = Path()
    points.forEachIndexed { index, point ->
        if (index ==
            0
        ) {
            line.moveTo(scale.x(point), scale.y(point.pricePln))
        } else {
            line.lineTo(scale.x(point), scale.y(point.pricePln))
        }
    }
    val area = Path().apply {
        addPath(line)
        lineTo(scale.x(points.last()), scale.bottom)
        lineTo(scale.x(points.first()), scale.bottom)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(alpha = 0.22f), Color.Transparent), endY = scale.bottom))
    drawPath(line, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private class Reference(val label: String, val y: Float, val color: Color)

private fun DrawScope.drawReference(
    line: Reference,
    right: Float,
    placer: LabelPlacer,
    patch: Color,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    drawLine(line.color, Offset(0f, line.y), Offset(right, line.y), 1.5.dp.toPx(), pathEffect = dash)
    val text = measurer.measure(line.label, style)
    val place = placer.place(line.y, Size(text.size.width.toFloat(), text.size.height.toFloat()))
    // With no free place the words must still be readable.
    if (!place.free) drawRect(patch, place.box.topLeft, place.box.size)
    drawText(text, topLeft = place.box.topLeft)
}

private fun DrawScope.drawAxisLabels(
    points: List<PricePoint>,
    scale: ChartScale,
    until: Instant?,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val y = scale.bottom + 8.dp.toPx()
    val zone = ZoneId.systemDefault()
    val first = measurer.measure(shortDayText(points.first().at.atZone(zone).toLocalDate()), style)
    drawText(first, topLeft = Offset(0f, y))
    val end = maxOf(points.last().at, until ?: Instant.MIN)
    if (end > points.first().at) {
        val last = measurer.measure(shortDayText(end.atZone(zone).toLocalDate()), style)
        drawText(last, topLeft = Offset(scale.right - last.size.width, y))
    }
}

private fun DrawScope.drawBubble(
    label: String,
    at: Offset,
    measurer: TextMeasurer,
    style: TextStyle,
    background: Color,
) {
    val text = measurer.measure(label, style)
    val padding = 8.dp.toPx()
    val box = Size(text.size.width + 2 * padding, text.size.height + padding)
    val left = (at.x - box.width / 2).coerceIn(0f, (size.width - box.width).coerceAtLeast(0f))
    val above = at.y - box.height - 12.dp.toPx()
    val top = if (above >= 0) above else at.y + 12.dp.toPx()
    drawRoundRect(background, Offset(left, top), box, CornerRadius(8.dp.toPx()))
    drawText(text, topLeft = Offset(left + padding, top + padding / 2))
}
