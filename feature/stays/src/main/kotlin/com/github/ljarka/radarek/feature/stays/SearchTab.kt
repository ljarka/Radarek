package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.SteadySlider
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.map.PolandMap
import com.github.ljarka.radarek.core.ui.map.rememberStayAreas
import com.github.ljarka.radarek.core.ui.theme.Dimens
import kotlin.math.roundToInt

private val MapHeight = 180.dp
private val MapFade = 72.dp
private val CellHeight = 60.dp
private val ButtonHeight = 56.dp
private const val MIN_PRICE = 50
private const val MAX_PRICE = 600
private const val PRICE_STEP = 10

@Composable
internal fun SearchTab(state: StaysUiState, links: StaysLinks, actions: StaysActions) {
    val query = state.query
    var picking by rememberSaveable { mutableStateOf(false) }
    var sheet by rememberSaveable { mutableStateOf<StaySheet?>(null) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Dimens.SpaceM)
            .padding(bottom = coveredBottom() + Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        // Searching needs the server just like the deals; better to say it before the form is filled.
        val reply = state.reply
        if (reply == StayReply.NoServer || reply == StayReply.OldServer || reply == StayReply.Off) {
            NoStays(reply, state.asking, actions.onRetry, links.onOpenSettings)
        }
        Where(query) { picking = true }
        SoftCard {
            Column {
                Row(Modifier.height(CellHeight)) {
                    Cell(rememberVectorPainter(Icons.Filled.DateRange), R.string.stays_when, rangeText(query.party)) {
                        sheet = StaySheet.DATES
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Cell(
                        painterResource(CoreR.drawable.ic_night),
                        R.string.stays_how_long,
                        nightsText(query.party.nights),
                    ) {
                        sheet = StaySheet.DATES
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.height(CellHeight)) {
                    Cell(painterResource(CoreR.drawable.ic_people), R.string.stays_who, partyText(query.party)) {
                        sheet = StaySheet.PEOPLE
                    }
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Cell(
                        rememberVectorPainter(Icons.Filled.Star),
                        R.string.stays_rating,
                        if (query.minRating == 0.0) {
                            stringResource(R.string.stays_any)
                        } else {
                            stringResource(R.string.stays_from, ratingText(query.minRating))
                        },
                    ) { sheet = StaySheet.RATING }
                }
            }
        }
        SoftCard { PriceLimit(query, actions.onQuery, Modifier.padding(Dimens.SpaceM)) }
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        ) { ExtraChips(query, actions.onQuery) }
        Button(
            { links.onSearch(query) },
            Modifier.fillMaxWidth().height(ButtonHeight),
            enabled = query.areas.isNotEmpty(),
        ) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Text(
                stringResource(R.string.stays_search),
                Modifier.padding(start = Dimens.SpaceS),
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
    sheet?.let { StayBottomSheet(it, query, state.today, actions.onQuery) { sheet = null } }
    if (picking) {
        AreaPickerDialog(query.areas, { actions.onQuery(query.copy(areas = it)) }, { picking = false })
    }
}

@Composable
private fun Where(query: StayQuery, onClick: () -> Unit) = SoftCard(onClick = onClick) {
    val areas = rememberStayAreas()
    val chosen = query.areas.mapNotNull { areas[it] }
    Box(Modifier.height(MapHeight)) {
        PolandMap(
            chosen,
            stringResource(R.string.stays_map_chosen),
            Modifier.fillMaxSize(),
            chosen = query.areas.toSet(),
            closer = true,
            bottom = MapFade,
            fadeTo = MaterialTheme.colorScheme.surfaceContainerLow,
        )
        Row(
            Modifier.align(Alignment.BottomStart).padding(Dimens.SpaceM),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column {
                Muted(stringResource(R.string.stays_where))
                Text(
                    if (query.areas.isEmpty()) {
                        stringResource(
                            R.string.stays_pick_area,
                        )
                    } else {
                        areasText(query.areas, areas)
                    },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
    }
}

@Composable
private fun RowScope.Cell(icon: Painter, title: Int, value: String, onClick: () -> Unit) = Row(
    Modifier.weight(1f).height(CellHeight).clickable(onClick = onClick).padding(horizontal = Dimens.SpaceM),
    horizontalArrangement = Arrangement.spacedBy(CardGap),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Column {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** The end of the slider means any price. */
@Composable
internal fun PriceLimit(query: StayQuery, onQuery: (StayQuery) -> Unit, modifier: Modifier = Modifier) =
    Column(modifier) {
        val label = stringResource(R.string.stays_price)
        val shown = query.maxPerNight?.let { stringResource(R.string.stays_up_to, priceText(it.toDouble())) }
            ?: stringResource(R.string.stays_any)
        Row {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(shown, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        SteadySlider(
            value = (query.maxPerNight ?: MAX_PRICE).toFloat(),
            onValueChange = {
                val price = (it / PRICE_STEP).roundToInt() * PRICE_STEP
                onQuery(query.copy(maxPerNight = price.takeIf { price < MAX_PRICE }))
            },
            valueRange = MIN_PRICE.toFloat()..MAX_PRICE.toFloat(),
            steps = 0,
            modifier = Modifier.semantics { contentDescription = "$label: $shown" },
        )
    }

@Composable
internal fun ExtraChips(query: StayQuery, onQuery: (StayQuery) -> Unit) {
    ToggleChip(stringResource(R.string.stays_breakfast), query.breakfast) {
        onQuery(query.copy(breakfast = !query.breakfast))
    }
    ToggleChip(stringResource(R.string.stays_free_cancellation), query.freeCancellation) {
        onQuery(query.copy(freeCancellation = !query.freeCancellation))
    }
    StayAmenity.entries.forEach { amenity ->
        val on = amenity in query.amenities
        ToggleChip(stringResource(amenity.label), on) {
            onQuery(query.copy(amenities = if (on) query.amenities - amenity else query.amenities + amenity))
        }
    }
}
