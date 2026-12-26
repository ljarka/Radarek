package com.github.ljarka.radarek.feature.details

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.PriceRepository
import com.github.ljarka.radarek.core.data.RuleSuggestion
import com.github.ljarka.radarek.core.data.ScanScheduler
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.WatchRepository
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.FlightSearchRepository
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.model.isFar
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Whether prices for the rule were asked for from the editor, and what came of it. */
enum class PriceCheck { NOT_ASKED, RUNNING, NOTHING_FOUND, FAILED }

/** The rule being edited; null while loading. */
data class RuleEditorUiState(
    val rule: WatchRule? = null,
    val homeAirports: List<String> = emptyList(),
    val serverOn: Boolean = false,
    val groups: List<AirportGroup> = emptyList(),
    /** Null when no price is known for the places and dates of the rule. */
    val suggestion: RuleSuggestion? = null,
    val check: PriceCheck = PriceCheck.NOT_ASKED,
) {
    val valid: Boolean
        get() = rule != null && rule.name.isNotBlank() && rule.origins.isNotEmpty() && rule.tripDays.isNotEmpty() &&
            rule.maxPricePln > 0
}

/** [ownPrice]: the limit is the user's, so a suggestion no longer replaces it. */
private data class Draft(val rule: WatchRule, val ownPrice: Boolean) {
    fun with(suggestion: RuleSuggestion?): WatchRule =
        if (ownPrice) rule else rule.copy(maxPricePln = suggestion?.price?.limit ?: 0.0)
}

private data class Checked(val query: SearchQuery, val outcome: PriceCheck)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RuleEditorViewModel @Inject constructor(
    handle: SavedStateHandle,
    private val watches: WatchRepository,
    private val scans: ScanScheduler,
    private val prices: PriceRepository,
    private val search: FlightSearchRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val ruleId = handle.toRoute<RuleEditorRoute>().ruleId
    private val draft = MutableStateFlow<Draft?>(null)
    private val checked = MutableStateFlow<Checked?>(null)
    private var checking: Job? = null

    private val suggestion: Flow<RuleSuggestion?> = draft.filterNotNull()
        // Only what decides about prices, so that typing a name does not read the history again.
        .map { it.rule.toQuery() to it.rule.includeBaggageInAlert }
        .distinctUntilChanged()
        .flatMapLatest { draft.value?.let { prices.observeSuggestion(it.rule) } ?: error("The draft never goes away") }

    val uiState: StateFlow<RuleEditorUiState> =
        combine(draft.filterNotNull(), suggestion, checked, settings.settings) { draft, suggestion, checked, settings ->
            RuleEditorUiState(
                rule = draft.with(suggestion),
                homeAirports = settings.homeAirports,
                serverOn = settings.serverOn,
                groups = settings.airportGroups,
                suggestion = suggestion,
                check = checked?.takeIf { it.query == draft.rule.toQuery() }?.outcome ?: PriceCheck.NOT_ASKED,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RuleEditorUiState())

    init {
        viewModelScope.launch {
            val rule = if (ruleId == NEW_RULE) {
                watches.takePrepared()
                    ?: WatchRule(name = "", origins = settings.current().homeAirports, maxPricePln = 0.0)
            } else {
                watches.observe(ruleId).filterNotNull().first()
            }
            draft.value = Draft(rule, ownPrice = rule.maxPricePln > 0)
        }
    }

    /** Everything but the price, see [setMaxPrice]. */
    fun change(rule: WatchRule) = draft.update { before ->
        // Hardly anything flies far without a change, so such a rule would never find a price.
        val becameFar = before != null && rule.toQuery().isFar && !before.rule.toQuery().isFar
        before?.copy(
            rule = rule.copy(
                maxPricePln = before.rule.maxPricePln,
                directOnly = rule.directOnly && !becameFar,
            ),
        )
    }

    /** From now on the price is the user's, also while the field is empty between two numbers. */
    fun setMaxPrice(price: Double?) = draft.update {
        it?.copy(rule = it.rule.copy(maxPricePln = price ?: 0.0), ownPrice = true)
    }

    /** Asks the sources now; what they find joins the history, and the suggestion follows from it. */
    fun checkPrices() {
        val query = draft.value?.rule?.toQuery() ?: return
        checking?.cancel()
        checking = viewModelScope.launch {
            checked.value = Checked(query, PriceCheck.RUNNING)
            val outcome = search.search(query)
            val failed =
                outcome.offers.isEmpty() &&
                    outcome.runs.any { it.status.isFailure || it.status == RunStatus.STILL_SEARCHING }
            checked.value = Checked(query, if (failed) PriceCheck.FAILED else PriceCheck.NOTHING_FOUND)
        }
    }

    fun save(onDone: () -> Unit) {
        val rule = uiState.value.takeIf { it.valid }?.rule ?: return
        viewModelScope.launch {
            watches.save(rule)
            // The first prices should not wait for the next background check.
            if (rule.enabled) scans.scanNow()
            onDone()
        }
    }

    fun delete(onDone: () -> Unit) {
        viewModelScope.launch {
            watches.remove(ruleId)
            onDone()
        }
    }

    companion object {
        /** Opens the editor for a rule that does not exist yet. */
        const val NEW_RULE = 0L
    }
}
