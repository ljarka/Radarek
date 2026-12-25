package com.github.ljarka.radarek.feature.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.PriceRepository
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.domain.PriceStats
import com.github.ljarka.radarek.core.domain.median
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.sources.toTrip
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface OfferDetailsUiState {
    data object Loading : OfferDetailsUiState

    data object Missing : OfferDetailsUiState

    data class Ready(
        val offer: FlightOffer,
        val baggagePln: Double,
        val history: List<PricePoint>,
        val stats: PriceStats,
        /** Median of the whole route and trip length, the one alerts use; null with too few prices. */
        val routeMedian: Double?,
        val saved: SavedOffer?,
    ) : OfferDetailsUiState
}

@HiltViewModel
class OfferDetailsViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val prices: PriceRepository,
    private val saved: SavedOfferRepository,
    settings: SettingsRepository,
    clock: Clock,
) : ViewModel() {
    private val offerKey = handle.toRoute<OfferDetailsRoute>().offerKey

    val uiState: StateFlow<OfferDetailsUiState> =
        combine(prices.observeOffer(offerKey), saved.observe(offerKey), settings.settings) {
                history,
                bookmark,
                settings,
            ->
            val offer = history.lastOrNull() ?: bookmark?.offer ?: return@combine OfferDetailsUiState.Missing
            val points = history.map { PricePoint(it.fetchedAt, it.price) }
            val route = prices.routeHistory(offer, before = Instant.MAX, withBaggage = false)
            OfferDetailsUiState.Ready(
                offer = offer,
                baggagePln = settings.baggage.estimate(offer),
                history = points,
                stats = PriceStats.from(points, clock.instant()),
                routeMedian = if (route.size >= settings.minSamples) median(route) else null,
                saved = bookmark,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), OfferDetailsUiState.Loading)

    private val ready: OfferDetailsUiState.Ready? get() = uiState.value as? OfferDetailsUiState.Ready

    fun save() {
        val offer = ready?.offer ?: return
        viewModelScope.launch { saved.save(offer) }
    }

    fun remove() {
        viewModelScope.launch { saved.remove(offerKey) }
    }

    fun setStatus(status: SavedStatus) = change { it.copy(status = status) }

    /** A target makes sense only for a flight that is checked, so setting one starts monitoring. */
    fun setNoteAndTarget(note: String, target: Double?) = change {
        val status = if (target != null && it.status == SavedStatus.CONSIDERING) SavedStatus.MONITORED else it.status
        it.copy(note = note.trim(), alertTargetPricePln = target, status = status)
    }

    fun recordPrice(price: Double) {
        val offer = ready?.offer ?: return
        viewModelScope.launch { prices.recordManual(offer.toTrip(), offer.airline, price, offer.bookingUrl) }
    }

    private fun change(transform: (SavedOffer) -> SavedOffer) {
        val bookmark = ready?.saved ?: return
        viewModelScope.launch { saved.update(transform(bookmark)) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
