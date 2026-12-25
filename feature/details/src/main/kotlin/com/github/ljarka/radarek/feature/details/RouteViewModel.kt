package com.github.ljarka.radarek.feature.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.DealsRepository
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RoutePrices
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** [prices] is null while they are being read. */
data class RouteUiState(
    val origin: String,
    val destination: String,
    val prices: RoutePrices? = null,
    val savedKeys: Set<String> = emptySet(),
)

@HiltViewModel
class RouteViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val deals: DealsRepository,
    private val saved: SavedOfferRepository,
) : ViewModel() {
    private val route = handle.toRoute<RoutePricesRoute>()
    private val prices = MutableStateFlow<RoutePrices?>(null)
    private val start = RouteUiState(route.origin, route.destination)

    val uiState: StateFlow<RouteUiState> = combine(prices, saved.offers) { prices, saved ->
        start.copy(prices = prices, savedKeys = saved.map { it.offer.offerKey }.toSet())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), start)

    init {
        viewModelScope.launch { prices.value = deals.route(route.origin, route.destination) }
    }

    fun toggleSaved(offer: FlightOffer) {
        viewModelScope.launch {
            if (offer.offerKey in uiState.value.savedKeys) saved.remove(offer.offerKey) else saved.save(offer)
        }
    }

    /** The details read the price history of this phone, and a trip from the server may not be there yet. */
    fun open(offer: FlightOffer, onReady: (String) -> Unit) {
        viewModelScope.launch {
            deals.remember(offer)
            onReady(offer.offerKey)
        }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
