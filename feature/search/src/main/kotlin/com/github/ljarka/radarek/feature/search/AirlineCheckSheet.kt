package com.github.ljarka.radarek.feature.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.TripRequest
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.TrustTag
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.LocalDate

/** "Sprawdź na stronie linii": opens an airline with the trip filled in and saves the price seen there. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AirlineCheckSheet(
    query: SearchQuery,
    linksFor: (TripRequest) -> List<AirlineLink>,
    onOpen: (AirlineLink) -> Unit,
    onSavePrice: (TripRequest, AirlineLink, String, Double) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        AirlineCheckContent(query, linksFor, onOpen, onSavePrice)
    }
}

@Composable
internal fun AirlineCheckContent(
    query: SearchQuery,
    linksFor: (TripRequest) -> List<AirlineLink>,
    onOpen: (AirlineLink) -> Unit,
    onSavePrice: (TripRequest, AirlineLink, String, Double) -> Unit,
) {
    var origin by rememberSaveable { mutableStateOf(query.origins.firstOrNull().orEmpty()) }
    var destination by rememberSaveable { mutableStateOf(query.destinations.singleOrNull().orEmpty()) }
    var depart by rememberSaveable { mutableStateOf(query.exactDepart) }
    var back by rememberSaveable { mutableStateOf(query.exactReturn) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val trip = tripOf(origin, destination, depart, back, query.passengers)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        Text(stringResource(R.string.check_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(R.string.check_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            CodeField(stringResource(CoreR.string.route_from), origin, { origin = it }, Modifier.weight(1f))
            CodeField(stringResource(CoreR.string.route_to), destination, { destination = it }, Modifier.weight(1f))
        }
        OutlinedButton(onClick = { picking = true }, Modifier.fillMaxWidth()) {
            Text(depart?.let { datesText(it, back) } ?: stringResource(R.string.check_pick_dates))
        }
        if (trip != null) {
            val links = remember(trip) { linksFor(trip) }
            links.forEach { link ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(link.source.name, style = MaterialTheme.typography.titleMedium)
                        TrustTag(link.source.trust)
                    }
                    Button(onClick = { onOpen(link) }) { Text(stringResource(R.string.check_open)) }
                }
            }
            FoundPrice(links) { link, airline, price -> onSavePrice(trip, link, airline, price) }
        }
    }
    if (picking) {
        TripDatesDialog(
            query.copy(exactDepart = depart, exactReturn = back),
            onPick = { from, to ->
                depart = from
                back = to
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun FoundPrice(links: List<AirlineLink>, onSave: (AirlineLink, String, Double) -> Unit) {
    val airlines = links.mapNotNull { link -> link.airline?.let { it to link } }
    var chosen by rememberSaveable { mutableStateOf(airlines.firstOrNull()?.first) }
    var price by rememberSaveable { mutableStateOf<Double?>(null) }
    Text(stringResource(R.string.check_found), style = MaterialTheme.typography.titleMedium)
    Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        airlines.forEach { (code, _) -> ToggleChip(Places.airline(code), code == chosen) { chosen = code } }
    }
    PriceField(stringResource(R.string.check_price), price, {
        price = it
    }, supporting = stringResource(R.string.check_price_hint))
    Button(
        onClick = {
            val link = airlines.find { it.first == chosen }
            val seen = price
            if (link != null && seen != null) onSave(link.second, link.first, seen)
        },
        enabled = chosen != null && (price ?: 0.0) > 0,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.check_save)) }
}

@Composable
private fun CodeField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) = OutlinedTextField(
    value = value,
    onValueChange = { onChange(it.uppercase().take(CODE_LENGTH)) },
    label = { Text(label) },
    supportingText = { Text(Places.city(value)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
    modifier = modifier,
)

private fun tripOf(
    origin: String,
    destination: String,
    depart: LocalDate?,
    back: LocalDate?,
    passengers: Int,
): TripRequest? {
    val from = Places.airportCode(origin) ?: return null
    val to = Places.airportCode(destination) ?: return null
    return depart?.let { TripRequest(from, to, it, back, passengers) }
}

private const val CODE_LENGTH = 3
