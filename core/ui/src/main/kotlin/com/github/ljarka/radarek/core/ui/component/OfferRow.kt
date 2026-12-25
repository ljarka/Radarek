package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.daysText
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.shortDayText
import com.github.ljarka.radarek.core.ui.format.timeText

private val Gap = 13.dp
private val RowPadding = 7.dp

/** One trip in a list where the destination is already known: dates, from where, hours, price and the star. */
@Composable
fun OfferRow(
    offer: FlightOffer,
    pricePln: Double,
    starred: Boolean,
    onToggleStar: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    priceNote: String? = null,
) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = RowPadding),
        horizontalArrangement = Arrangement.spacedBy(Gap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DateTile(offer.departDate, offer.returnDate)
        Column(Modifier.weight(1f)) {
            Text(fromText(offer), style = MaterialTheme.typography.titleSmall)
            Text(
                tripText(offer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(priceText(pricePln), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            listOfNotNull(priceNote, ageText(offer)).forEach { note ->
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        StarButton(starred, onToggleStar)
    }
}

/** `Źródło: Ryanair, 25 gru, 19:24`: every source of [offers] with its newest reading, and a warning about old prices. */
@Composable
fun sourcesText(offers: List<FlightOffer>): String {
    val names = offers.flatMap { it.sourceIds }.distinct().joinToString(transform = Places::source)
    val moment = momentText(offers.maxOf { it.fetchedAt })
    val only = offers.singleOrNull()
    val foundOn = only?.foundOn
    return when {
        offers.none { it.isCached } -> stringResource(R.string.offer_source, names, moment)
        only == null -> stringResource(R.string.offer_source_mixed, names, moment)
        foundOn != null -> stringResource(R.string.offer_source_cached, names, shortDayText(foundOn))
        else -> stringResource(R.string.offer_source_cached_unknown, names)
    }
}

/** `Ryanair, Wizz Air`. */
fun airlinesText(offer: FlightOffer): String = offer.airlines.map(Places::airline).distinct().joinToString()

/** `z 24 gru` for a price that is not live. */
@Composable
private fun ageText(offer: FlightOffer): String? = when {
    !offer.isCached -> null

    else -> offer.foundOn?.let { stringResource(R.string.offer_found_on, shortDayText(it)) }
        ?: stringResource(R.string.offer_found_earlier)
}

/** `Poznań, 7 dni`. */
@Composable
fun fromText(offer: FlightOffer): String =
    listOfNotNull(Places.city(offer.origin), offer.returnDate?.let { daysText(offer.tripDays) }).joinToString()

/** The airline with whatever makes this trip different from a plain return flight, and the hours below. */
@Composable
private fun tripText(offer: FlightOffer): String {
    val there = offer.departTime?.let(::timeText)
    val back = offer.returnTime?.let(::timeText)
    val hours = if (there != null && back != null) stringResource(R.string.trip_times, there, back) else there
    val other = if (offer.isOpenJaw) {
        stringResource(
            R.string.trip_back_other,
            Places.city(offer.returnFrom ?: offer.destination),
            Places.city(offer.returnTo ?: offer.origin),
        )
    } else {
        null
    }
    val tickets = if (offer.isSeparateTickets) stringResource(R.string.trip_separate_tickets) else null
    val about = listOfNotNull(airlinesText(offer), tickets, stopsText(offer)).joinToString()
    return listOfNotNull(about, listOfNotNull(hours, other).joinToString().ifEmpty { null }).joinToString("\n")
}

@Composable
private fun stopsText(offer: FlightOffer): String? {
    val changes = (offer.ticketsThere.dropLast(1) + offer.ticketsBack.dropLast(1)).map { Places.city(it.destination) }
    return when {
        changes.isNotEmpty() -> stringResource(R.string.trip_change, changes.distinct().joinToString())
        offer.isDirect -> null
        else -> stringResource(R.string.tag_stops, offer.stops)
    }
}
