package com.github.ljarka.radarek.feature.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.PriceRepository
import com.github.ljarka.radarek.core.data.RuleHistory
import com.github.ljarka.radarek.core.data.ScanScheduler
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.WatchRepository
import com.github.ljarka.radarek.core.domain.PriceStats
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.WatchRule
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface RuleDetailsUiState {
    data object Loading : RuleDetailsUiState

    data object Missing : RuleDetailsUiState

    data class Ready(
        val rule: WatchRule,
        val history: RuleHistory,
        val stats: PriceStats,
        /** Baggage of the cheapest flight, to show both of its prices. */
        val cheapestBaggagePln: Double?,
        val testData: Boolean,
        val scanning: Boolean,
    ) : RuleDetailsUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RuleDetailsViewModel @Inject constructor(
    handle: SavedStateHandle,
    prices: PriceRepository,
    settings: SettingsRepository,
    private val watches: WatchRepository,
    private val scans: ScanScheduler,
    clock: Clock,
) : ViewModel() {
    private val ruleId = handle.toRoute<RuleDetailsRoute>().ruleId

    val uiState: StateFlow<RuleDetailsUiState> = watches.observe(ruleId).flatMapLatest { rule ->
        if (rule == null) return@flatMapLatest flowOf(RuleDetailsUiState.Missing)
        combine(prices.observeRule(rule), settings.settings, scans.manualScan) { history, settings, scan ->
            RuleDetailsUiState.Ready(
                rule = rule,
                history = history,
                stats = PriceStats.from(history.points, clock.instant()),
                cheapestBaggagePln = history.cheapest?.let(settings.baggage::estimate),
                testData = settings.testData,
                scanning = scan != null,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleDetailsUiState.Loading)

    fun setEnabled(enabled: Boolean) {
        viewModelScope.launch { watches.setEnabled(ruleId, enabled) }
    }

    fun scanNow() = scans.scanNow()
}
