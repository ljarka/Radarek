package com.github.ljarka.radarek.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.ljarka.radarek.core.domain.isNews
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAlert
import com.github.ljarka.radarek.core.model.StaySourceState
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.WatchedStay
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import com.github.ljarka.radarek.core.sources.StayClient
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Everything the phone remembers about watched stays; the server looks after the prices. */
@Serializable
data class StayWatchState(
    val watches: List<StayWatch> = emptyList(),
    /** What the server said last, by the id of the watch. */
    val known: Map<String, WatchedStay> = emptyMap(),
    val source: StaySourceState? = null,
    /** The price of the last notification. */
    val told: Map<String, Double> = emptyMap(),
    /** Newest first. */
    val alerts: List<StayAlert> = emptyList(),
    /** The newest alerts that the user has not looked at. */
    val unread: Int = 0,
)

@Singleton
class StayWatches @Inject constructor(private val store: DataStore<Preferences>) {
    val state: Flow<StayWatchState> = store.data.map(::read).distinctUntilChanged()

    suspend fun save(watch: StayWatch) = update { state ->
        state.copy(
            watches = state.watches.filterNot { it.id == watch.id } + watch,
            // Another limit is another question, so the old answer does not silence the new one.
            told = state.told - watch.id,
        )
    }

    suspend fun remove(id: String) = update { state ->
        state.copy(
            watches = state.watches.filterNot { it.id == id },
            known = state.known - id,
            told = state.told - id,
        )
    }

    suspend fun setRead() = update { it.copy(unread = 0) }

    internal suspend fun update(change: (StayWatchState) -> StayWatchState) {
        store.edit { it[KEY] = json.encodeToString(change(read(it))) }
    }

    private fun read(preferences: Preferences): StayWatchState = try {
        preferences[KEY]?.let { json.decodeFromString<StayWatchState>(it) }
    } catch (_: SerializationException) {
        null
    } ?: StayWatchState()

    private companion object {
        val KEY = stringPreferencesKey("stay_watches")
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** Shows a notification about a stay. Implemented with Android, replaced in tests. */
interface StayNotifier {
    /** The words for [stay], for the notification and the list of alerts. */
    fun words(watch: StayWatch, stay: Stay): Pair<String, String>

    fun notify(alert: StayAlert)
}

/** Takes over from the server what it knows about watched stays and announces what is worth it. */
@Singleton
class StayChecker @Inject constructor(
    private val client: StayClient,
    private val settings: SettingsRepository,
    private val watches: StayWatches,
    private val notifier: StayNotifier,
    private val clock: Clock,
) {
    private val oneAtATime = Mutex()

    /** False when the server could not be asked. */
    suspend fun check(): Boolean = oneAtATime.withLock {
        val current = settings.current()
        val today = LocalDate.now(clock)
        val watched = watches.state.first().watches.filter { it.enabled && !it.isOver(today) }
        if (!current.usesServer) return@withLock false
        val answer = try {
            client.putWatches(current.serverAccess, watched)
            if (watched.isEmpty()) return@withLock true
            client.watched(current.serverAccess)
        } catch (_: RemoteScraperException) {
            return@withLock false
        }
        val known = answer.watches.associateBy { it.id }
        val fresh = mutableListOf<StayAlert>()
        watches.update { state ->
            fresh.clear() // DataStore may repeat this block.
            watched.forEach { watch ->
                val item = known[watch.id] ?: return@forEach
                val stay = item.stay ?: return@forEach
                val earlier = item.history.filter { it.date < today }.map { it.price }
                if (watch.isNews(stay, state.told[watch.id], earlier)) {
                    val (title, message) = notifier.words(watch, stay)
                    fresh += StayAlert(watch.id, title, message, stay, watch.adults, watch.children, clock.instant())
                }
            }
            state.copy(
                known = known,
                source = answer.source,
                told = state.told + fresh.associate { it.watchId to checkNotNull(it.stay.perNight) },
                alerts = (fresh + state.alerts).take(MAX_ALERTS),
                unread = state.unread + fresh.size,
            )
        }
        fresh.forEach(notifier::notify)
        true
    }

    private companion object {
        const val MAX_ALERTS = 100
    }
}
