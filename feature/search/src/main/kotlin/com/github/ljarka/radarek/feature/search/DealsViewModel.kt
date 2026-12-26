package com.github.ljarka.radarek.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.DealsAnswer
import com.github.ljarka.radarek.core.data.DealsRepository
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.data.SettingsRepository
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

/** [answer] is null until the server answers for the first time. */
data class DealsUiState(
    val answer: DealsAnswer? = null,
    val savedKeys: Set<String> = emptySet(),
    val homeAirports: List<String> = emptyList(),
    /** Asking again, with the previous answer still shown. */
    val asking: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DealsViewModel @Inject constructor(
    private val deals: DealsRepository,
    saved: SavedOfferRepository,
    settings: SettingsRepository,
    doctor: ConnectionDoctor,
) : ViewModel() {
    private val asked = MutableStateFlow(0)

    private val asking = MutableStateFlow(false)

    /** Asked again after [refresh], when the server changes and when a broken connection is back. */
    private val answers = combine(asked, deals.server) { _, _ -> }.flatMapLatest {
        doctor.untilConnected(broken = { (it as? DealsAnswer.Failed)?.broken }, ask = ::ask)
    }

    private suspend fun ask(): DealsAnswer {
        asking.value = true
        try {
            return deals.deals()
        } finally {
            asking.value = false
        }
    }

    val uiState: StateFlow<DealsUiState> =
        combine(answers, saved.offers, settings.settings, asking) { answer, saved, settings, asking ->
            DealsUiState(answer, saved.map { it.offer.offerKey }.toSet(), settings.homeAirports, asking)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), DealsUiState())

    fun refresh() = asked.update { it + 1 }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
