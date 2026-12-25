package com.github.ljarka.radarek.feature.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.ManualScan
import com.github.ljarka.radarek.core.data.PriceRepository
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.data.ScanScheduler
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.WatchRepository
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.WatchRule
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A bookmark with its newest price. */
data class SavedItem(val saved: SavedOffer, val latest: FlightOffer, val baggagePln: Double)

data class RuleItem(val rule: WatchRule, val cheapest: FlightOffer?)

data class SavedUiState(
    val loading: Boolean = true,
    val offers: List<SavedItem> = emptyList(),
    val rules: List<RuleItem> = emptyList(),
    val scan: ManualScan? = null,
    val testData: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SavedViewModel @Inject constructor(
    saved: SavedOfferRepository,
    private val watches: WatchRepository,
    private val prices: PriceRepository,
    private val settings: SettingsRepository,
    private val scans: ScanScheduler,
) : ViewModel() {
    private val offers: Flow<List<SavedItem>> = saved.offers.flatMapLatest { all ->
        each(all) { bookmark ->
            combine(prices.observeOffer(bookmark.offer.offerKey), settings.settings) { history, settings ->
                val latest = history.lastOrNull() ?: bookmark.offer
                SavedItem(bookmark, latest, settings.baggage.estimate(latest))
            }
        }
    }

    private val rules: Flow<List<RuleItem>> = watches.rules.flatMapLatest { all ->
        each(all) { rule -> prices.observeRule(rule).map { RuleItem(rule, it.cheapest) } }
    }

    val uiState: StateFlow<SavedUiState> =
        combine(offers, rules, scans.manualScan, settings.settings) { offers, rules, scan, settings ->
            SavedUiState(loading = false, offers = offers, rules = rules, scan = scan, testData = settings.testData)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavedUiState())

    fun setEnabled(rule: WatchRule, enabled: Boolean) {
        viewModelScope.launch { watches.setEnabled(rule.id, enabled) }
    }

    fun scanNow() = scans.scanNow()

    private inline fun <T, reified R> each(items: List<T>, transform: (T) -> Flow<R>): Flow<List<R>> =
        if (items.isEmpty()) flowOf(emptyList()) else combine(items.map(transform)) { it.toList() }
}
