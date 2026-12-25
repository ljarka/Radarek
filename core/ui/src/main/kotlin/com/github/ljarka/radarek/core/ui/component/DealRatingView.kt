package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.github.ljarka.radarek.core.domain.DealLevel
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlin.math.absoluteValue
import kotlin.math.roundToInt

/** The verdict and the reason for it in one line. */
@Composable
fun DealRatingRow(rating: DealRating, modifier: Modifier = Modifier) {
    Row(
        modifier,
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tag(levelText(rating), levelTone(rating))
        Text(
            reasonText(rating),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** [DealRatingRow] with a scale from the cheapest to the dearest recorded price. */
@Composable
fun DealRatingDetails(rating: DealRating, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        DealRatingRow(rating)
        val median = rating.median ?: return@Column
        // The rated price itself may lie outside what was recorded before.
        val low = minOf(rating.lowest ?: rating.price, rating.price)
        val high = maxOf(rating.highest ?: rating.price, rating.price)
        if (high > low) {
            PriceScale(low, high, median, rating.price)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                ScaleLabel(stringResource(R.string.rating_lowest, priceText(low)))
                ScaleLabel(stringResource(R.string.rating_highest, priceText(high)))
            }
        }
        ScaleLabel(stringResource(R.string.rating_basis))
    }
}

@Composable
private fun ScaleLabel(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** A track with a tick at the median and a dot at the price. The text around it says the same. */
@Composable
private fun PriceScale(low: Double, high: Double, median: Double, price: Double) {
    val colors = MaterialTheme.colorScheme
    Canvas(Modifier.fillMaxWidth().height(Dimens.SpaceL)) {
        val radius = size.height / 3
        val middle = size.height / 2
        fun x(value: Double) = radius + ((value - low) / (high - low)).toFloat() * (size.width - 2 * radius)
        drawLine(
            colors.surfaceContainerHighest,
            Offset(radius, middle),
            Offset(size.width - radius, middle),
            strokeWidth = radius,
            cap = StrokeCap.Round,
        )
        drawLine(
            colors.onSurfaceVariant,
            Offset(x(median), 0f),
            Offset(x(median), size.height),
            strokeWidth = radius / 3,
        )
        drawCircle(colors.surface, radius * 1.3f, Offset(x(price), middle))
        drawCircle(colors.primary, radius, Offset(x(price), middle))
    }
}

@Composable
private fun levelText(rating: DealRating): String {
    val level = stringResource(
        when (rating.level) {
            DealLevel.GREAT -> R.string.rating_great
            DealLevel.GOOD -> R.string.rating_good
            DealLevel.FAIR -> R.string.rating_fair
            DealLevel.HIGH -> R.string.rating_high
            DealLevel.UNKNOWN -> R.string.rating_unknown
        },
    )
    return if (rating.certain ||
        rating.level == DealLevel.UNKNOWN
    ) {
        level
    } else {
        stringResource(R.string.rating_hint, level)
    }
}

private fun levelTone(rating: DealRating): TagTone = when {
    !rating.certain -> TagTone.NEUTRAL
    rating.level == DealLevel.GREAT || rating.level == DealLevel.GOOD -> TagTone.GOOD
    rating.level == DealLevel.HIGH -> TagTone.BAD
    else -> TagTone.NEUTRAL
}

@Composable
private fun reasonText(rating: DealRating): String {
    val collected = if (rating.enoughSamples) {
        pluralStringResource(R.plurals.rating_days, rating.daysSeen, rating.daysSeen)
    } else {
        stringResource(R.string.rating_samples, rating.samples, rating.neededSamples)
    }
    val drop = rating.dropPct?.roundToInt() ?: return collected
    val comparison = when {
        rating.isLowest && drop > 0 -> stringResource(R.string.rating_record, rating.daysSeen, drop)
        drop > 0 -> stringResource(R.string.rating_below, drop)
        drop < 0 -> stringResource(R.string.rating_above, drop.absoluteValue)
        else -> stringResource(R.string.rating_equal)
    }
    return if (rating.certain) comparison else "$comparison, $collected"
}
