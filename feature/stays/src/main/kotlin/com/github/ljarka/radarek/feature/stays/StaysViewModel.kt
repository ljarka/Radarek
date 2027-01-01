package com.github.ljarka.radarek.feature.stays

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.StayPhotos
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.data.StayRepository
import com.github.ljarka.radarek.core.data.StayWatchState
import com.github.ljarka.radarek.core.data.StayWatches
import com.github.ljarka.radarek.core.model.StayDeals
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

internal const val STOP_AFTER_MILLIS = 5_000L

/** [reply] is null until the server answers for the first time. */
data class StaysUiState(
    val today: LocalDate,
    val query: StayQuery,
    val reply: StayReply<StayDeals>? = null,
    val asking: Boolean = false,
    val watched: StayWatchState = StayWatchState(),
) {
    val deals: StayDeals?
        get() = when (reply) {
            is StayReply.Found -> reply.value
            is StayReply.Failed -> reply.last
            else -> null
        }
}

/** The deals of the whole country; also behind the screen of one region. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StaysViewModel @Inject constructor(
    private val stays: StayRepository,
    watches: StayWatches,
    doctor: ConnectionDoctor,
    val watching: StayWatching,
    val photos: StayPhotos,
    private val memory: SavedStateHandle,
    clock: Clock,
) : ViewModel() {
    private val today = LocalDate.now(clock)
    private val first = StayQuery.first(today)
    private val query = memory.getStateFlow(QUERY, first.toText()).map {
        // The app may be opened again after the chosen dates.
        StayQuery.of(it).takeIf { query -> query.party.checkIn > today } ?: first
    }
    private val asked = MutableStateFlow(0)
    private val asking = MutableStateFlow(false)

    private val replies = combine(asked, stays.server) { _, _ -> }.flatMapLatest {
        doctor.untilConnected(broken = { (it as? StayReply.Failed)?.broken }, ask = ::ask)
    }

    private suspend fun ask(): StayReply<StayDeals> {
        asking.value = true
        try {
            return stays.deals()
        } finally {
            asking.value = false
        }
    }

    val uiState: StateFlow<StaysUiState> =
        combine(query, replies, asking, watches.state) { query, reply, asking, watched ->
            StaysUiState(today, query, reply, asking, watched)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), StaysUiState(today, first))

    fun refresh() = asked.update { it + 1 }

    fun setQuery(query: StayQuery) {
        memory[QUERY] = query.toText()
    }

    private companion object {
        const val QUERY = "query"
    }
}
