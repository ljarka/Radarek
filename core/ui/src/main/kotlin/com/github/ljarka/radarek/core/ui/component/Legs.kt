package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.dayText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.timeText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

private val PathWidth = 56.dp
private val PathHeight = 8.dp
private const val MINUTES_IN_HOUR = 60

/** The widest codes, so that the routes there and back line up. */
private val CodeWidth = 36.dp

/** The way there and back, one line each. An airport other than expected stands out. */
@Composable
internal fun Legs(offer: FlightOffer) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Leg(R.string.leg_there, offer.departDate, offer.departTime, Stop(offer.origin), Stop(offer.destination))
        offer.returnDate?.let { date ->
            Leg(
                R.string.leg_back,
                date,
                offer.returnTime,
                Stop(offer.returnFrom ?: offer.destination, offer.returnFrom != null),
                Stop(offer.returnTo ?: offer.origin, offer.returnTo != null),
            )
        }
    }
}

/** Every ticket of a joined trip with its airline and price, and how long the change takes. */
@Composable
internal fun TicketLegs(offer: FlightOffer) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        listOf(
            R.string.leg_there to offer.ticketsThere,
            R.string.leg_back to offer.ticketsBack,
        ).forEach { (way, tickets) ->
            tickets.forEachIndexed { index, ticket ->
                val time = ticket.departAt.toLocalTime()
                Leg(way, ticket.departAt.toLocalDate(), time, Stop(ticket.origin), Stop(ticket.destination))
                Note(stringResource(R.string.ticket_line, Places.airline(ticket.airline), priceText(ticket.price)))
                tickets.getOrNull(index + 1)?.let(ticket::changeTo)?.let {
                    Note(stringResource(R.string.ticket_change, Places.city(ticket.destination), durationText(it)))
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun durationText(time: Duration): String {
    val minutes = time.toMinutes() % MINUTES_IN_HOUR
    return if (minutes == 0L) {
        stringResource(R.string.duration_hours, time.toHours())
    } else {
        stringResource(R.string.duration_hours_minutes, time.toHours(), minutes)
    }
}

private data class Stop(val airport: String, val isOther: Boolean = false)

@Composable
private fun Leg(description: Int, date: LocalDate, time: LocalTime?, from: Stop, to: Stop) {
    val moment = listOfNotNull(dayText(date), time?.let(::timeText)).joinToString()
    val spoken = stringResource(description, moment, Places.city(from.airport), Places.city(to.airport))
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Airport(from)
        FlightPath()
        Airport(to)
        Text(
            moment,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Airport(stop: Stop) = Text(
    stop.airport,
    Modifier.widthIn(min = CodeWidth),
    style = MaterialTheme.typography.labelLarge,
    fontWeight = FontWeight.SemiBold,
    color = if (stop.isOther) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
)

/** A dashed route from an open dot to a full one. */
@Composable
private fun FlightPath() {
    val color = MaterialTheme.colorScheme.secondary
    Canvas(Modifier.width(PathWidth).height(PathHeight)) {
        val dot = size.height / 2 - 1.dp.toPx()
        val line = 1.5.dp.toPx()
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))
        val end = Offset(size.width - dot - line, center.y)
        drawLine(color, Offset(2 * dot + line, center.y), end, line, pathEffect = dash)
        drawCircle(color, dot, Offset(dot + line / 2, center.y), style = Stroke(line))
        drawCircle(color, dot, end)
    }
}
