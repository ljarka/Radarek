package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class StaySheet { DATES, PEOPLE, RATING, FILTERS }

private const val OLDEST_CHILD = 17
private const val USUAL_CHILD = 7
private val Ratings = listOf(0.0, 4.0, DEFAULT_RATING, 5.0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StayBottomSheet(
    sheet: StaySheet,
    query: StayQuery,
    today: LocalDate,
    onQuery: (StayQuery) -> Unit,
    onClose: () -> Unit,
) = ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
    SheetContent(sheet, query, today, onQuery)
}

@Composable
internal fun SheetContent(sheet: StaySheet, query: StayQuery, today: LocalDate, onQuery: (StayQuery) -> Unit) = Column(
    Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding()
        .padding(horizontal = Dimens.SpaceL).padding(bottom = Dimens.SpaceL),
    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
) {
    when (sheet) {
        StaySheet.DATES -> Dates(query.party, today) { onQuery(query.copy(party = it)) }
        StaySheet.PEOPLE -> People(query.party) { onQuery(query.copy(party = it)) }
        StaySheet.RATING -> RatingChoice(query, onQuery)
        StaySheet.FILTERS -> Filters(query, onQuery)
    }
}

@Composable
private fun Title(text: Int) = Text(stringResource(text), style = MaterialTheme.typography.headlineSmall)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Dates(party: StayParty, today: LocalDate, onChange: (StayParty) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val weekends = weekends(today)
    Title(R.string.stays_when)
    Muted(stringResource(R.string.stays_weekends))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        weekends.forEach { friday ->
            val weekend = party.copy(checkIn = friday)
            ToggleChip(rangeText(weekend), party.checkIn == friday) { onChange(weekend) }
        }
    }
    OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.DateRange, contentDescription = null)
        Text(
            if (party.checkIn in weekends) stringResource(R.string.stays_other_date) else rangeText(party),
            Modifier.padding(start = Dimens.SpaceS),
        )
    }
    Stepper(stringResource(R.string.stays_how_long), party.nights, 1..MAX_NIGHTS) { onChange(party.copy(nights = it)) }
    if (picking) {
        ArrivalDialog(
            party.checkIn,
            today,
            {
                onChange(party.copy(checkIn = it))
                picking = false
            },
            { picking = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArrivalDialog(chosen: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberDatePickerState(
        chosen.toUtcMillis(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis.toUtcDate() > today
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = { picker.selectedDateMillis?.let { onPick(it.toUtcDate()) } }) {
                Text(stringResource(R.string.stays_pick))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(CoreR.string.cancel)) } },
    ) { DatePicker(picker, showModeToggle = false) }
}

/** The date picker counts in midnights of UTC. */
private fun LocalDate.toUtcMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toUtcDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

@Composable
private fun People(party: StayParty, onChange: (StayParty) -> Unit) {
    Title(R.string.stays_who)
    Stepper(stringResource(R.string.stays_adults), party.adults, 1..MAX_ADULTS) { onChange(party.copy(adults = it)) }
    Stepper(stringResource(R.string.stays_children), party.children.size, 0..MAX_CHILDREN) { count ->
        onChange(party.copy(children = List(count) { party.children.getOrElse(it) { USUAL_CHILD } }))
    }
    if (party.children.isNotEmpty()) Muted(stringResource(R.string.stays_ages_hint))
    party.children.forEachIndexed { index, age ->
        val label = stringResource(R.string.stays_age, index + 1)
        Stepper(label, age, 0..OLDEST_CHILD, pluralStringResource(R.plurals.stays_years, age, age)) { changed ->
            onChange(party.copy(children = party.children.toMutableList().also { it[index] = changed }))
        }
    }
}

@Composable
internal fun Stepper(
    label: String,
    value: Int,
    range: IntRange,
    shown: String = value.toString(),
    onChange: (Int) -> Unit,
) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    val fewer = stringResource(R.string.stays_fewer, label)
    IconButton(
        { onChange(value - 1) },
        Modifier.semantics { contentDescription = fewer },
        enabled = value > range.first,
    ) { Text("−", style = MaterialTheme.typography.titleLarge) }
    Text(shown, style = MaterialTheme.typography.titleMedium)
    val more = stringResource(R.string.stays_more, label)
    IconButton(
        { onChange(value + 1) },
        Modifier.semantics { contentDescription = more },
        enabled = value < range.last,
    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RatingChoice(query: StayQuery, onQuery: (StayQuery) -> Unit) {
    Title(R.string.stays_rating)
    Muted(stringResource(R.string.stays_rating_hint))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Ratings.forEach { rating ->
            val label = if (rating == 0.0) {
                stringResource(R.string.stays_any)
            } else {
                stringResource(R.string.stays_from, ratingText(rating))
            }
            ToggleChip(label, query.minRating == rating) { onQuery(query.copy(minRating = rating)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Filters(query: StayQuery, onQuery: (StayQuery) -> Unit) {
    PriceLimit(query, onQuery)
    RatingChoice(query, onQuery)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) { ExtraChips(query, onQuery) }
}
