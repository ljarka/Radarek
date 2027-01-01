package com.github.ljarka.radarek.feature.stays

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.StayPhotos
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.data.StayRepository
import com.github.ljarka.radarek.core.data.StayWatches
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayWatch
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

/** [stay] is what was known before, until [reply] brings today's price. */
data class StayPlaceUiState(
    val party: StayParty,
    val stay: Stay? = null,
    val reply: StayReply<StayDetails>? = null,
    val asking: Boolean = false,
    val watch: StayWatch? = null,
) {
    val details: StayDetails? = (reply as? StayReply.Found)?.value

    /** What the star and the button watch; null for a place without a history. */
    val watchable: Stay? = if (details == null) stay?.takeIf { it.hasHistory } else details.known
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StayPlaceViewModel @Inject constructor(
    private val stays: StayRepository,
    watches: StayWatches,
    doctor: ConnectionDoctor,
    val watching: StayWatching,
    val photos: StayPhotos,
    memory: SavedStateHandle,
) : ViewModel() {
    private val route = memory.toRoute<StayPlaceRoute>()
    private val party = route.party()
    private val before = stays.seen(route.id, party)
    private val asked = MutableStateFlow(0)
    private val asking = MutableStateFlow(false)

    private val replies = asked.flatMapLatest {
        doctor.untilConnected(broken = { (it as? StayReply.Failed)?.broken }, ask = ::ask)
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    private suspend fun ask(): StayReply<StayDetails> {
        asking.value = true
        try {
            return stays.place(route.id, party)
        } finally {
            asking.value = false
        }
    }

    val uiState: StateFlow<StayPlaceUiState> = combine(replies, asking, watches.state) { reply, asking, watched ->
        val details = (reply as? StayReply.Found)?.value
        val now = details?.stay
        val id = StayWatch.placeId(details?.known?.id ?: route.id, party)
        StayPlaceUiState(
            party,
            now ?: before ?: watched.known[id]?.stay,
            reply,
            asking,
            watched.watches.find { it.id == id },
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS),
        StayPlaceUiState(party, before, asking = true),
    )

    fun refresh() = asked.update { it + 1 }
}
