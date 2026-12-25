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
import java.time.ZoneId
import kotlin.math.abs

private val ChartHeight = 220.dp

/**
 * Price over time, with the median and the alert threshold as labelled dashed lines. Touch and drag
 * to read single prices. [points] are ordered by time.
 */
@Composable
fun PriceChart(points: List<PricePoint>, median: Double?, threshold: Double?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val ink = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val measurer = rememberTextMeasurer()
    val patch = colors.surfaceContainerLow
    val medianLabel = stringResource(R.string.chart_median)
    val thresholdLabel = stringResource(R.string.chart_threshold)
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
        val scale = ChartScale(points, listOfNotNull(median, threshold), size, 14.dp.toPx(), 28.dp.toPx())
        drawAxisLabels(points, scale, measurer, ink)
        drawPrices(points, scale, colors.primary)
        val medianY = median?.let(scale::y)
        val thresholdY = threshold?.let(scale::y)
        // Labels of close lines go to opposite sides of their lines.
        val medianAbove = medianY != null && (thresholdY == null || medianY <= thresholdY)
        if (median != null && medianY != null) {
            drawReference(
                "$medianLabel ${priceText(median)}",
                medianY,
                medianAbove,
                colors.onSurfaceVariant,
                patch,
                measurer,
                ink,
            )
        }
        if (threshold != null && thresholdY != null) {
            drawReference(
                "$thresholdLabel ${priceText(threshold)}",
                thresholdY,
                medianY != null && !medianAbove,
                colors.secondary,
                patch,
                measurer,
                ink,
            )
        }
        val selected = touchX?.let { x -> points.minBy { abs(scale.x(it) - x) } }
        val marked = selected ?: points.last()
        val center = Offset(scale.x(marked), scale.y(marked.pricePln))
        if (selected !=
            null
        ) {
            drawLine(colors.outline, Offset(center.x, 0f), Offset(center.x, scale.bottom), 1.dp.toPx())
        }
        drawCircle(colors.surface, 7.dp.toPx(), center)
        drawCircle(colors.primary, 5.dp.toPx(), center)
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
) {
    private val start = points.first().at.toEpochMilli()
    private val span = (points.last().at.toEpochMilli() - start).coerceAtLeast(1)
    private val single = points.size == 1
    private val prices = points.map { it.pricePln } + references
    private val padding = ((prices.max() - prices.min()) * 0.12).coerceAtLeast(5.0)
    private val low = prices.min() - padding
    private val high = prices.max() + padding
    private val side = 8f
    private val width = size.width - 2 * side
    private val top = top
    val bottom = size.height - bottomSpace

    fun x(point: PricePoint): Float =
        if (single) side + width / 2 else side + width * ((point.at.toEpochMilli() - start).toFloat() / span)

    fun y(price: Double): Float = (bottom - (bottom - top) * ((price - low) / (high - low))).toFloat()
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

private fun DrawScope.drawReference(
    label: String,
    y: Float,
    above: Boolean,
    color: Color,
    patch: Color,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
    drawLine(color, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = dash)
    val text = measurer.measure(label, style)
    val gap = 2.dp.toPx()
    val corner = Offset(4.dp.toPx(), if (above) y - text.size.height - gap else y + gap)
    // The price line may run behind the words.
    drawRect(patch, corner, Size(text.size.width.toFloat(), text.size.height.toFloat()))
    drawText(text, topLeft = corner)
}

private fun DrawScope.drawAxisLabels(
    points: List<PricePoint>,
    scale: ChartScale,
    measurer: TextMeasurer,
    style: TextStyle,
) {
    val y = scale.bottom + 8.dp.toPx()
    val zone = ZoneId.systemDefault()
    val first = measurer.measure(shortDayText(points.first().at.atZone(zone).toLocalDate()), style)
    drawText(first, topLeft = Offset(4.dp.toPx(), y))
    if (points.size > 1) {
        val last = measurer.measure(shortDayText(points.last().at.atZone(zone).toLocalDate()), style)
        drawText(last, topLeft = Offset(size.width - last.size.width - 4.dp.toPx(), y))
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
