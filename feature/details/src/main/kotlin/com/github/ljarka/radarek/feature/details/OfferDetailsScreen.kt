package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.DealRatingDetails
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.MessageState
import com.github.ljarka.radarek.core.ui.component.OfferCard
import com.github.ljarka.radarek.core.ui.component.PriceChart
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.StarButton
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens

class OfferDetailsActions(
    val onBack: () -> Unit = {},
    val onSave: () -> Unit = {},
    val onRemove: () -> Unit = {},
    val onStatus: (SavedStatus) -> Unit = {},
    val onNoteAndTarget: (String, Double?) -> Unit = { _, _ -> },
    val onRecordPrice: (Double) -> Unit = {},
    val onOpenAirline: (FlightOffer) -> Unit = {},
    val onOpenPage: (String) -> Unit = {},
    val onOpenRoute: (FlightOffer) -> Unit = {},
)

@Composable
fun OfferDetailsScreen(
    onBack: () -> Unit,
    onOpenRoute: (String, String) -> Unit,
    viewModel: OfferDetailsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    OfferDetailsContent(
        state,
        OfferDetailsActions(
            onBack = onBack,
            onSave = viewModel::save,
            onRemove = viewModel::remove,
            onStatus = viewModel::setStatus,
            onNoteAndTarget = viewModel::setNoteAndTarget,
            onRecordPrice = viewModel::recordPrice,
            onOpenAirline = { context.openAirlinePage(it.bookingUrl) },
            onOpenPage = context::openAirlinePage,
            onOpenRoute = { onOpenRoute(it.origin, it.destination) },
        ),
    )
}

@Composable
fun OfferDetailsContent(state: OfferDetailsUiState, actions: OfferDetailsActions, modifier: Modifier = Modifier) {
    val ready = state as? OfferDetailsUiState.Ready
    Scaffold(
        modifier = modifier,
        topBar = {
            DetailsTopBar(
                ready?.let {
                    Places.city(it.offer.destination)
                } ?: stringResource(R.string.details_offer),
                actions.onBack,
            ) {
                if (ready != null) {
                    val saved = ready.saved != null
                    StarButton(saved, if (saved) actions.onRemove else actions.onSave)
                }
            }
        },
    ) { padding ->
        val content = Modifier.fillMaxSize().padding(padding)
        when (state) {
            OfferDetailsUiState.Loading -> LoadingState(content)

            OfferDetailsUiState.Missing -> MessageState(
                stringResource(R.string.details_missing),
                content,
                stringResource(R.string.details_missing_hint),
            )

            is OfferDetailsUiState.Ready -> Offer(state, actions, content)
        }
    }
}

@Composable
private fun Offer(state: OfferDetailsUiState.Ready, actions: OfferDetailsActions, modifier: Modifier) {
    var enteringPrice by rememberSaveable { mutableStateOf(false) }
    val offer = state.offer
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        if (offer.isTestData) TestDataBanner()
        OfferCard(
            offer = offer,
            baggagePln = state.baggagePln,
            rating = null,
            onClick = { actions.onOpenAirline(offer) },
            withMap = true,
        )
        BuyButtons(offer, actions)
        SectionCard(stringResource(R.string.details_rating)) { DealRatingDetails(state.rating) }
        SectionCard(stringResource(R.string.details_history)) {
            PriceChart(state.history, state.routeMedian, state.saved?.alertTargetPricePln)
            OutlinedButton(onClick = { actions.onOpenRoute(offer) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.details_route_history))
            }
        }
        StatGrid(offerStats(state))
        // A real price does not belong to an invented flight.
        if (!offer.isTestData) {
            OutlinedButton(onClick = { enteringPrice = true }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.details_enter_price))
            }
        }
        if (state.saved == null) {
            OutlinedButton(onClick = actions.onSave, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.details_save))
            }
        } else {
            Bookmark(state.saved, actions)
        }
    }
    if (enteringPrice) {
        PriceDialog(
            onSave = {
                actions.onRecordPrice(it)
                enteringPrice = false
            },
            onDismiss = { enteringPrice = false },
        )
    }
}

/** Where to check the price and buy: one page, or one for every ticket. */
@Composable
private fun BuyButtons(offer: FlightOffer, actions: OfferDetailsActions) {
    if (offer.isSeparateTickets) {
        offer.tickets.forEach { ticket ->
            val route = "${Places.city(ticket.origin)} – ${Places.city(ticket.destination)}"
            Button(onClick = { actions.onOpenPage(ticket.bookingUrl) }, Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.details_open_ticket, Places.airline(ticket.airline), route))
            }
        }
        val hasChange = offer.stops > 0
        Hint(if (hasChange) R.string.details_tickets_with_change else R.string.details_tickets)
        return
    }
    val wayBack = offer.returnBookingUrl
    val label = when {
        wayBack != null -> R.string.details_open_there
        offer.bookingUrl.startsWith(AVIASALES_PAGE) -> R.string.details_open_aviasales
        offer.bookingUrl.startsWith(GOOGLE_FLIGHTS_PAGE) -> R.string.details_open_google
        else -> R.string.details_open_airline
    }
    Button(onClick = { actions.onOpenAirline(offer) }, Modifier.fillMaxWidth()) { Text(stringResource(label)) }
    if (wayBack != null) {
        Button(onClick = { actions.onOpenPage(wayBack) }, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.details_open_back))
        }
        Hint(R.string.details_two_tickets)
    }
}

@Composable
private fun Hint(text: Int) = Text(
    stringResource(text),
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

private const val AVIASALES_PAGE = "https://www.aviasales.com/"
private const val GOOGLE_FLIGHTS_PAGE = "https://www.google.com/travel/flights"

@Composable
private fun offerStats(state: OfferDetailsUiState.Ready): List<Stat> {
    val none = stringResource(R.string.details_none)
    val change = state.stats.changeVsPrevious
    return listOf(
        Stat(stringResource(R.string.details_low), state.stats.allTimeLow?.let(::priceText) ?: none),
        Stat(
            stringResource(R.string.details_change),
            when {
                change == null -> none
                change > 0 -> "+" + priceText(change)
                else -> priceText(change)
            },
        ),
        Stat(
            stringResource(R.string.details_median),
            state.routeMedian?.let(::priceText) ?: stringResource(R.string.details_collecting),
        ),
        Stat(
            stringResource(R.string.details_with_baggage),
            state.baggagePln?.let { priceText(state.offer.price + it) }
                ?: stringResource(R.string.details_baggage_unknown),
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Bookmark(saved: SavedOffer, actions: OfferDetailsActions) {
    var note by rememberSaveable(saved.id) { mutableStateOf(saved.note) }
    var target by rememberSaveable(saved.id) { mutableStateOf(saved.alertTargetPricePln) }
    SectionCard(stringResource(R.string.details_bookmark)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            SavedStatus.entries.forEach { status ->
                ToggleChip(stringResource(status.label()), status == saved.status) { actions.onStatus(status) }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            label = { Text(stringResource(R.string.details_note)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )
        PriceField(
            stringResource(R.string.details_target),
            target,
            { target = it },
            supporting = stringResource(R.string.details_target_hint),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Button(
                onClick = { actions.onNoteAndTarget(note, target) },
                enabled = note.trim() != saved.note || target != saved.alertTargetPricePln,
            ) { Text(stringResource(R.string.details_save_changes)) }
            TextButton(onClick = actions.onRemove) { Text(stringResource(R.string.details_remove)) }
        }
    }
}

private fun SavedStatus.label(): Int = when (this) {
    SavedStatus.CONSIDERING -> R.string.status_considering
    SavedStatus.MONITORED -> R.string.status_monitored
    SavedStatus.BOUGHT -> R.string.status_bought
    SavedStatus.REJECTED -> R.string.status_rejected
}

@Composable
private fun PriceDialog(onSave: (Double) -> Unit, onDismiss: () -> Unit) {
    var price by rememberSaveable { mutableStateOf<Double?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.details_enter_price), textAlign = TextAlign.Start) },
        text = { PriceField(stringResource(R.string.details_price_label), price, { price = it }) },
        confirmButton = {
            TextButton(onClick = { price?.let(onSave) }, enabled = (price ?: 0.0) > 0) {
                Text(stringResource(R.string.details_save_price))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(CoreR.string.cancel)) } },
    )
}
