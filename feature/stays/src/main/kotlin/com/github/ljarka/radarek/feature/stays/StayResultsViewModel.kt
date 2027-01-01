package com.github.ljarka.radarek.feature.stays

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.StayPhotos
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.data.StayRepository
import com.github.ljarka.radarek.core.data.StayWatches
import com.github.ljarka.radarek.core.domain.StaySort
import com.github.ljarka.radarek.core.domain.sortedFor
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.model.StayWatch
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** [reply] is null while the server searches. */
data class StayResultsUiState(
    val query: StayQuery,
    val sort: StaySort = StaySort.DEAL,
    val reply: StayReply<StayResults>? = null,
    val watches: List<StayWatch> = emptyList(),
) {
    val found: StayResults? = (reply as? StayReply.Found)?.value
    val shown: List<Stay> = found?.stays.orEmpty().filter(query.filter::matches).sortedFor(sort)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StayResultsViewModel @Inject constructor(
    private val stays: StayRepository,
    watches: StayWatches,
    val watching: StayWatching,
    val photos: StayPhotos,
    memory: SavedStateHandle,
) : ViewModel() {
    private val query = MutableStateFlow(StayQuery.of(memory.toRoute<StayResultsRoute>().query))
    private val sort = MutableStateFlow(StaySort.DEAL)
    private val asked = MutableStateFlow(0)

    /** Looking at one place and coming back does not search again; that would cost the source for nothing. */
    private val replies = asked.flatMapLatest {
        flow {
            emit(null)
            emit(stays.search(query.value.areas, query.value.party))
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    val uiState: StateFlow<StayResultsUiState> = combine(query, sort, replies, watches.state) {
            query,
            sort,
            reply,
            watched,
        ->
        StayResultsUiState(query, sort, reply, watched.watches)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), StayResultsUiState(query.value))

    fun refresh() = asked.update { it + 1 }

    fun setSort(sort: StaySort) {
        this.sort.value = sort
    }

    /** Only the filters change here; other dates or regions are another search. */
    fun setQuery(query: StayQuery) {
        this.query.value = query
    }
}
