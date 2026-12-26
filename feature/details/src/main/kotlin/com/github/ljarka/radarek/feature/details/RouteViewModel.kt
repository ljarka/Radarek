package com.github.ljarka.radarek.feature.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.DealsRepository
import com.github.ljarka.radarek.core.data.RouteAnswer
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RoutePrices
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** [prices] is null while they are being read. */
data class RouteUiState(
    val origin: String,
    val destination: String,
    val prices: RoutePrices? = null,
    val savedKeys: Set<String> = emptySet(),
    /** The server could not be asked, so [prices] are only those that this phone has read. */
    val broken: BrokenConnection? = null,
    val asking: Boolean = false,
)

@HiltViewModel
class RouteViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val deals: DealsRepository,
    private val saved: SavedOfferRepository,
    doctor: ConnectionDoctor,
) : ViewModel() {
    private val route = handle.toRoute<RoutePricesRoute>()
    private val asked = MutableStateFlow(0)
    private val asking = MutableStateFlow(false)
    private val start = RouteUiState(route.origin, route.destination)

    @OptIn(ExperimentalCoroutinesApi::class)
    private val answers = asked.flatMapLatest { doctor.untilConnected(broken = RouteAnswer::broken, ask = ::ask) }

    private suspend fun ask(): RouteAnswer {
        asking.value = true
        try {
            return deals.route(route.origin, route.destination)
        } finally {
            asking.value = false
        }
    }

    val uiState: StateFlow<RouteUiState> = combine(answers, saved.offers, asking) { answer, saved, asking ->
        start.copy(
            prices = answer.prices,
            savedKeys = saved.map { it.offer.offerKey }.toSet(),
            broken = answer.broken,
            asking = asking,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), start)

    fun refresh() = asked.update { it + 1 }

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
