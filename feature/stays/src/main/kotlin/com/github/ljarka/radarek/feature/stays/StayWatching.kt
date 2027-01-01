package com.github.ljarka.radarek.feature.stays

import com.github.ljarka.radarek.core.data.AppScope
import com.github.ljarka.radarek.core.data.StayChecker
import com.github.ljarka.radarek.core.data.StayWatches
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** People have to like a place at least this much to be told about it in a watched region. */
private const val AREA_RATING = 4.0

/** Starts and ends watching; the server learns about it at once, even when the screen is already closed. */
class StayWatching @Inject constructor(
    private val watches: StayWatches,
    private val checker: StayChecker,
    @param:AppScope private val scope: CoroutineScope,
) {
    fun toggle(stay: Stay, party: StayParty) = toggle(
        StayWatch(
            id = StayWatch.placeId(stay.id, party),
            kind = StayWatchKind.PLACE,
            name = stay.name,
            placeId = stay.id,
            photo = stay.photo,
            checkIn = party.checkIn,
            nights = party.nights,
            adults = party.adults,
            children = party.children,
        ),
    )

    fun toggleArea(area: String, name: String) = toggle(
        StayWatch(StayWatch.areaId(area), StayWatchKind.AREA, name, area = area, minRating = AREA_RATING),
    )

    fun save(watch: StayWatch) = change { watches.save(watch) }

    fun remove(watch: StayWatch) = change { watches.remove(watch.id) }

    fun setRead() {
        scope.launch { watches.setRead() }
    }

    private fun toggle(watch: StayWatch) = change {
        if (watches.state.first().watches.any { it.id == watch.id }) watches.remove(watch.id) else watches.save(watch)
    }

    private fun change(block: suspend () -> Unit) {
        scope.launch {
            block()
            checker.check()
        }
    }
}

/** What is watched, to fill the stars. */
internal fun Collection<StayWatch>.has(stay: Stay, party: StayParty) =
    any { it.id == StayWatch.placeId(stay.id, party) }
