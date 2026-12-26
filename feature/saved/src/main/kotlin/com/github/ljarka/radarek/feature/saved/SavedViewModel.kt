package com.github.ljarka.radarek.feature.saved

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.ManualScan
import com.github.ljarka.radarek.core.data.PriceRepository
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.data.ScanScheduler
import com.github.ljarka.radarek.core.data.ServerOutage
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.WatchRepository
import com.github.ljarka.radarek.core.domain.DealRating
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
data class SavedItem(val saved: SavedOffer, val latest: FlightOffer, val baggagePln: Double?, val rating: DealRating)

data class RuleItem(val rule: WatchRule, val cheapest: FlightOffer?)

data class SavedUiState(
    val loading: Boolean = true,
    val offers: List<SavedItem> = emptyList(),
    val rules: List<RuleItem> = emptyList(),
    val scan: ManualScan? = null,
    val testData: Boolean = false,
    /** The last check of the rules did not reach the server. */
    val outage: ServerOutage? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SavedViewModel @Inject constructor(
    private val saved: SavedOfferRepository,
    private val watches: WatchRepository,
    private val prices: PriceRepository,
    private val settings: SettingsRepository,
    private val scans: ScanScheduler,
    doctor: ConnectionDoctor,
) : ViewModel() {
    private val offers: Flow<List<SavedItem>> = saved.offers.flatMapLatest { all ->
        each(all) { bookmark ->
            combine(prices.observeOffer(bookmark.offer.offerKey), settings.settings) { history, _ ->
                val rated = prices.rateOne(history.lastOrNull() ?: bookmark.offer)
                SavedItem(bookmark, rated.offer, rated.baggagePln, rated.rating)
            }
        }
    }

    private val rules: Flow<List<RuleItem>> = watches.rules.flatMapLatest { all ->
        each(all) { rule -> prices.observeRule(rule).map { RuleItem(rule, it.cheapest) } }
    }

    val uiState: StateFlow<SavedUiState> =
        combine(offers, rules, scans.manualScan, settings.settings, doctor.outage) {
                offers,
                rules,
                scan,
                settings,
                outage,
            ->
            SavedUiState(
                loading = false,
                offers = offers,
                rules = rules,
                scan = scan,
                testData = settings.testData,
                outage = outage,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SavedUiState())

    fun remove(offer: SavedOffer) {
        viewModelScope.launch { saved.remove(offer.offer.offerKey) }
    }

    /** Undoes [remove], with the note and target price. */
    fun restore(offer: SavedOffer) {
        viewModelScope.launch { saved.restore(offer) }
    }

    fun setEnabled(rule: WatchRule, enabled: Boolean) {
        viewModelScope.launch { watches.setEnabled(rule.id, enabled) }
    }

    /** A rule for any destination from the home airports, for those who do not care where they fly. */
    fun watchAnywhere(name: String) {
        viewModelScope.launch {
            watches.save(
                WatchRule(
                    name = name,
                    origins = settings.current().homeAirports,
                    maxPricePln = ANYWHERE_LIMIT,
                    minDropVsMedianPct = ANYWHERE_DROP_PCT,
                ),
            )
            scans.scanNow()
        }
    }

    fun scanNow() = scans.scanNow()

    private inline fun <T, reified R> each(items: List<T>, transform: (T) -> Flow<R>): Flow<List<R>> =
        if (items.isEmpty()) flowOf(emptyList()) else combine(items.map(transform)) { it.toList() }

    private companion object {
        const val ANYWHERE_LIMIT = 250.0
        const val ANYWHERE_DROP_PCT = 20
    }
}
