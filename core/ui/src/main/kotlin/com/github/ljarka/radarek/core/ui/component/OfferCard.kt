package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.format.daysText
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.timeText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlin.math.roundToInt

/** One flight: route and dates on the left, both prices on the right, where it was found, [actions] in the bottom row. */
@Composable
fun OfferCard(
    offer: FlightOffer,
    baggagePln: Double,
    rating: DealRating?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    footer: @Composable () -> Unit = {},
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = Dimens.Hairline),
    ) {
        Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceM)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
                    Text(
                        Places.city(offer.destination),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text("${offer.origin} → ${offer.destination}", style = MaterialTheme.typography.labelLarge)
                    Text(
                        datesText(offer.departDate, offer.returnDate),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PriceColumn(offer, baggagePln)
            }
            if (rating != null) DealRatingRow(rating)
            OfferTags(offer)
            Text(
                stringResource(R.string.offer_source, Places.source(offer.sourceId), momentText(offer.fetchedAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            footer()
            if (actions != null) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    verticalAlignment = Alignment.CenterVertically,
                    content = actions,
                )
            }
        }
    }
}

@Composable
private fun PriceColumn(offer: FlightOffer, baggagePln: Double) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            priceText(offer.price),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            stringResource(R.string.offer_with_baggage, priceText(offer.price + baggagePln)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val original = offer.originalPrice
        if (original != null) {
            Text(
                stringResource(R.string.offer_converted, original.roundToInt(), offer.originalCurrency.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OfferTags(offer: FlightOffer) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
    ) {
        if (offer.isTestData) Tag(stringResource(R.string.tag_test), TagTone.WARNING)
        Tag(Places.airline(offer.airline))
        offer.returnDate?.let { Tag(daysText(offer.tripDays)) }
        Tag(
            if (offer.isDirect) {
                stringResource(
                    R.string.tag_direct,
                )
            } else {
                stringResource(R.string.tag_stops, offer.stops)
            },
        )
        val times = listOfNotNull(offer.departTime, offer.returnTime)
        if (times.isNotEmpty()) Tag(times.joinToString(" / ") { timeText(it) })
    }
}
