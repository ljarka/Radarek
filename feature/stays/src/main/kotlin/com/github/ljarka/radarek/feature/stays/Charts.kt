package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.StayWeekend
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.shortDayText
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val BarsHeight = 176.dp
private val BarTop = 24.dp
private val BarGap = 6.dp
private val BarShape = RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)
private const val PALE = 0.38f
private val StripHeight = 64.dp
private val StripLine = 44.dp

/** The lowest price of every weekend as bars from zero; a tap chooses the weekend. */
@Composable
internal fun WeekendBars(weekends: List<StayWeekend>, chosen: StayWeekend?, onChoose: (StayWeekend) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val highest = weekends.mapNotNull { it.stay?.perNight }.maxOrNull() ?: return
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(BarGap)) {
        weekends.forEach { weekend ->
            val price = weekend.stay?.perNight
            val dates = rangeText(weekend.checkIn, weekend.checkIn.plusDays((weekend.stay?.nights ?: 2).toLong()))
            val spoken = if (price == null) {
                stringResource(R.string.stays_weekend_none, dates)
            } else {
                stringResource(R.string.stays_weekend_price, dates, priceText(price))
            }
            val selected = weekend == chosen
            Column(
                Modifier.weight(1f)
                    .selectable(selected, enabled = price != null, role = Role.RadioButton) { onChoose(weekend) }
                    .semantics { contentDescription = spoken },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.height(BarsHeight), contentAlignment = Alignment.BottomCenter) {
                    if (price != null) {
                        Column(Modifier.fillMaxHeight(), Arrangement.Bottom, Alignment.CenterHorizontally) {
                            Text(
                                "%.0f".format(price),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                                maxLines = 1,
                            )
                            Box(
                                Modifier.padding(top = Dimens.SpaceXs).fillMaxWidth()
                                    .height((BarsHeight - BarTop) * (price / highest).toFloat())
                                    .background(colors.secondary.copy(alpha = if (selected) 1f else PALE), BarShape),
                            )
                        }
                    }
                }
                Text(
                    shortDayText(weekend.checkIn).replace(' ', '\n'),
                    Modifier.padding(top = Dimens.SpaceXs),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (selected) colors.onSurface else colors.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** This price among the prices of similar places, on one line from the lowest to the highest. */
@Composable
internal fun SimilarStrip(price: Double, similar: List<Double>, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val ink = MaterialTheme.typography.labelMedium.copy(color = colors.onSurfaceVariant)
    val own = stringResource(R.string.stays_this_one, priceText(price))
    Canvas(modifier.fillMaxWidth().height(StripHeight).semantics { contentDescription = own }) {
        val all = similar + price
        val low = all.min()
        val span = (all.max() - low).takeIf { it > 0 } ?: 1.0
        val edge = 12.dp.toPx()
        val line = StripLine.toPx()
        fun x(value: Double) = edge + ((value - low) / span).toFloat() * (size.width - edge * 2)
        drawLine(colors.outlineVariant, Offset(edge, line), Offset(size.width - edge, line), 2.dp.toPx())
        similar.forEach {
            drawCircle(colors.surfaceContainerLow, 7.dp.toPx(), Offset(x(it), line))
            drawCircle(colors.outline, 5.dp.toPx(), Offset(x(it), line))
        }
        drawCircle(colors.surfaceContainerLow, 10.dp.toPx(), Offset(x(price), line))
        drawCircle(colors.secondary, 8.dp.toPx(), Offset(x(price), line))
        val label = measurer.measure(own, ink.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold))
        val left = (x(price) - label.size.width / 2).coerceIn(0f, size.width - label.size.width)
        drawText(label, topLeft = Offset(left, line - 14.dp.toPx() - label.size.height))
    }
}

/** What the marks of [SimilarStrip] are. */
@Composable
internal fun StripLegend() = Row(
    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
    verticalAlignment = Alignment.CenterVertically,
) {
    Box(Modifier.size(Dimens.SpaceS).background(MaterialTheme.colorScheme.outline, CircleShape))
    Muted(stringResource(R.string.stays_similar_mark))
}
