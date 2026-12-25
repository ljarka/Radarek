package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.daysText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.map.RouteMap
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlin.math.roundToInt

private val HeaderGap = 13.dp

/** One trip on its own: dates, city and both prices, a line for each flight, where it was found, [actions] below. */
@Composable
fun OfferCard(
    offer: FlightOffer,
    baggagePln: Double?,
    rating: DealRating?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    withMap: Boolean = false,
    footer: @Composable () -> Unit = {},
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    SoftCard(modifier, onClick) {
        Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(HeaderGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DateTile(offer.departDate, offer.returnDate)
                Column(Modifier.weight(1f)) {
                    Text(Places.city(offer.destination), style = MaterialTheme.typography.titleLarge)
                    Text(
                        listOfNotNull(
                            Regions.countryOf(offer.destination)?.takeIf { it != Places.city(offer.destination) },
                            offer.returnDate?.let { daysText(offer.tripDays) },
                        ).joinToString(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                PriceColumn(offer, baggagePln)
            }
            if (rating != null) DealRatingRow(rating)
            if (withMap) RouteMap(offer)
            if (offer.isSeparateTickets) TicketLegs(offer) else Legs(offer)
            OfferTags(offer)
            footer()
            Text(
                sourcesText(listOf(offer)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actions != null) {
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
private fun PriceColumn(offer: FlightOffer, baggagePln: Double?) {
    Column(horizontalAlignment = Alignment.End) {
        Text(
            priceText(offer.price),
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            if (baggagePln == null) {
                stringResource(R.string.offer_baggage_unknown)
            } else {
                stringResource(R.string.offer_with_baggage, priceText(offer.price + baggagePln))
            },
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
        Tag(airlinesText(offer))
        Tag(
            if (offer.isDirect) {
                stringResource(
                    R.string.tag_direct,
                )
            } else {
                stringResource(R.string.tag_stops, offer.stops)
            },
        )
        if (offer.isSeparateTickets) {
            Tag(stringResource(R.string.tag_separate_tickets, offer.tickets.size), TagTone.WARNING)
        }
        if (offer.isOpenJaw) Tag(stringResource(R.string.tag_open_jaw), TagTone.WARNING)
    }
}
