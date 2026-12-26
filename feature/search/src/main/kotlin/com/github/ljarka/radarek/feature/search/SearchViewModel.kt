package com.github.ljarka.radarek.feature.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.PriceRepository
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.SourceRegistry
import com.github.ljarka.radarek.core.data.WatchRepository
import com.github.ljarka.radarek.core.domain.OfferSort
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.domain.sortedFor
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.Climate
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.FlightSearchRepository
import com.github.ljarka.radarek.core.model.SearchPreset
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.TripRequest
import com.github.ljarka.radarek.core.model.TypicalWeather
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.model.isFar
import com.github.ljarka.radarek.core.model.withoutFilters
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What one search brought. [runs] tell why a source has nothing. With [broken] nobody could be asked, and the offers
 * are those that the phone still remembers.
 */
data class SearchResults(val offers: List<RatedOffer>, val runs: List<SourceRun>, val broken: BrokenConnection? = null)

/** An airline page for the user to check, and the airline code a typed-in price is saved under. */
data class AirlineLink(val source: SourceInfo, val airline: String?, val url: String)

data class SearchUiState(
    val query: SearchQuery = SearchQuery(),
    val searching: Boolean = false,
    val results: SearchResults? = null,
    val sort: OfferSort = OfferSort.BASE_PRICE,
    val formOpen: Boolean = true,
    val presets: List<SearchPreset> = emptyList(),
    val groups: List<AirportGroup> = emptyList(),
    val homeAirports: List<String> = emptyList(),
    val serverOn: Boolean = false,
    val savedKeys: Set<String> = emptySet(),
    val sourceNames: Map<String, String> = emptyMap(),
    val testData: Boolean = false,
    /** What to expect on the dates of the trip. */
    val weatherFrom: List<TypicalWeather> = emptyList(),
    val weatherTo: List<TypicalWeather> = emptyList(),
) {
    val canSearch: Boolean get() = query.origins.isNotEmpty() && !searching
}

private data class Work(
    val query: SearchQuery = SearchQuery(),
    val searching: Boolean = false,
    val results: SearchResults? = null,
    val sort: OfferSort = OfferSort.BASE_PRICE,
    val formOpen: Boolean = true,
    /** What the user had before the app added changes for far places; null when it has not. */
    val directBefore: Boolean? = null,
)

/** Far places have few direct flights, so choosing only such ones adds flights with a change, and leaving them undoes it. */
private fun Work.with(query: SearchQuery): Work = when {
    query.isFar && !this.query.isFar -> copy(query = query.copy(directOnly = false), directBefore = query.directOnly)

    directBefore != null && !query.isFar -> copy(query = query.copy(directOnly = directBefore), directBefore = null)

    // Cleared filters stay cleared also after leaving the far places.
    directBefore == false && query == query.withoutFilters() -> copy(query = query, directBefore = true)

    else -> copy(query = query)
}

@HiltViewModel
class SearchViewModel @Inject constructor(
    private val search: FlightSearchRepository,
    private val prices: PriceRepository,
    private val saved: SavedOfferRepository,
    private val watches: WatchRepository,
    private val settings: SettingsRepository,
    private val registry: SourceRegistry,
    private val doctor: ConnectionDoctor,
    private val clock: Clock,
) : ViewModel() {
    private val work = MutableStateFlow(Work())
    private var running: Job? = null

    val uiState: StateFlow<SearchUiState> =
        combine(work, settings.settings, saved.offers, search.sources()) { work, settings, saved, sources ->
            val months = work.query.months(LocalDate.now(clock))
            SearchUiState(
                query = work.query,
                searching = work.searching,
                results = work.results?.let { it.copy(offers = it.offers.sortedFor(work.sort)) },
                sort = work.sort,
                formOpen = work.formOpen,
                presets = settings.presets,
                groups = settings.airportGroups,
                homeAirports = settings.homeAirports,
                serverOn = settings.serverOn,
                savedKeys = saved.map { it.offer.offerKey }.toSet(),
                sourceNames = sources.associate { it.id to it.name },
                testData = settings.testData,
                weatherFrom = Climate.typical(work.query.origins, months),
                weatherTo = Climate.typical(work.query.destinations, months),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), SearchUiState())

    fun setQuery(query: SearchQuery) = work.update { it.with(query) }

    fun searchWithChanges() {
        work.update { it.copy(query = it.query.copy(directOnly = false)) }
        search()
    }

    fun searchWithoutFilters() {
        work.update { it.with(it.query.withoutFilters()) }
        search()
    }

    fun setSort(sort: OfferSort) = work.update { it.copy(sort = sort) }

    fun openForm() {
        // A search that only waits for the connection is not worth repeating behind the form.
        if (!work.value.searching) running?.cancel()
        work.update { it.copy(formOpen = true) }
    }

    fun search() {
        val query = work.value.query
        running?.cancel()
        running = viewModelScope.launch {
            work.update { it.copy(results = null, formOpen = false) }
            // Collected only while the screen is visible.
            val seen = work.subscriptionCount.map { it > 0 }
            doctor.untilConnected(seen, broken = SearchResults::broken) { ask(query) }
                .collect { results -> work.update { it.copy(results = results) } }
        }
    }

    private suspend fun ask(query: SearchQuery): SearchResults {
        work.update { it.copy(searching = true) }
        try {
            val outcome = search.search(query)
            val broken = doctor.diagnose(outcome.runs)
            val offers = if (broken == null) outcome.offers else prices.remembered(query)
            return SearchResults(prices.rate(offers), outcome.runs, broken)
        } finally {
            work.update { it.copy(searching = false) }
        }
    }

    fun cancel() {
        running?.cancel()
        openForm()
    }

    fun savePreset(name: String) = changeSettings { presets ->
        presets.filterNot { it.name == name } + SearchPreset(name, work.value.query)
    }

    fun removePreset(preset: SearchPreset) = changeSettings { it - preset }

    private fun changeSettings(change: (List<SearchPreset>) -> List<SearchPreset>) {
        viewModelScope.launch { settings.update { it.copy(presets = change(it.presets)) } }
    }

    fun saveGroup(name: String) {
        val airports = work.value.query.destinations
        viewModelScope.launch {
            settings.update { current ->
                current.copy(
                    airportGroups =
                        current.airportGroups.filterNot { it.name == name } + AirportGroup(name, airports),
                )
            }
        }
    }

    fun toggleSaved(offer: FlightOffer) {
        viewModelScope.launch {
            if (offer.offerKey in uiState.value.savedKeys) saved.remove(offer.offerKey) else saved.save(offer)
        }
    }

    /** Prepares a rule out of the current search for the editor, which suggests a price and saves it. */
    fun watch(name: String, onPrepared: (Long) -> Unit) {
        val query = work.value.query
        val rule = WatchRule(
            name = name,
            origins = query.origins,
            destinations = query.destinations,
            tripDays = query.tripLength.toList(),
            departWeekdays = query.departWeekdays,
            returnWeekdays = query.returnWeekdays,
            monthsAhead = query.monthsAhead,
            exactDepart = query.exactDepart,
            exactReturn = query.exactReturn,
            departHours = query.departHours,
            returnHours = query.returnHours,
            openJaw = query.openJaw,
            separateTickets = query.separateTickets,
            directOnly = query.directOnly,
            airlines = query.airlines,
            maxPricePln = query.maxPricePln ?: 0.0,
        )
        watches.prepare(rule)
        onPrepared(rule.id)
    }

    fun airlineLinks(trip: TripRequest): List<AirlineLink> =
        registry.real.map { AirlineLink(it.info, it.info.airlines.firstOrNull(), it.bookingUrl(trip)) }

    fun recordPrice(trip: TripRequest, link: AirlineLink, airline: String, price: Double, onSaved: (String) -> Unit) {
        viewModelScope.launch { onSaved(prices.recordManual(trip, airline, price, link.url).offerKey) }
    }

    private companion object {
        const val STOP_AFTER_MILLIS = 5_000L
    }
}
