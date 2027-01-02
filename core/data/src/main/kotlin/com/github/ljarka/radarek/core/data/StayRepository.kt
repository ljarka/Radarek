package com.github.ljarka.radarek.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import com.github.ljarka.radarek.core.sources.ServerAccess
import com.github.ljarka.radarek.core.sources.StayClient
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** What a question about stays ended with. */
sealed interface StayReply<out T> {
    data class Found<T>(val value: T) : StayReply<T>

    /** Prices of stays come only through the user's server. */
    data object NoServer : StayReply<Nothing>

    /** The server is from before stays, or does not know something that this app asks about. */
    data object OldServer : StayReply<Nothing>

    /** The server knows stays, but nobody has turned them on. */
    data object Off : StayReply<Nothing>

    /** The server still searches after a long while. */
    data object TooLong : StayReply<Nothing>

    /** [last] is what it said before, when the phone still has it. */
    data class Failed<T>(val broken: BrokenConnection, val last: T? = null) : StayReply<T>
}

/** Prices of places to stay, asked through the server. */
@Singleton
class StayRepository @Inject constructor(
    private val client: StayClient,
    private val settings: SettingsRepository,
    private val store: DataStore<Preferences>,
    private val doctor: ConnectionDoctor,
    private val clock: Clock,
) {
    /** What was last seen of a place, so that its screen has something to show while the newest price comes. */
    private val seen = LinkedHashMap<String, Stay>()

    /** Changes when the server is connected, disconnected or replaced. */
    val server: Flow<Any?> = settings.settings.map {
        if (it.usesServer) it.serverAccess else null
    }.distinctUntilChanged()

    suspend fun deals(): StayReply<StayDeals> {
        val reply = ask { client.deals(it) }
        return when (reply) {
            is StayReply.Found -> reply.also {
                store.edit { it[DEALS] = json.encodeToString(reply.value) }
                remember(reply.value.deals + reply.value.weekends.mapNotNull { it.stay })
            }

            is StayReply.Failed -> reply.copy(last = lastDeals())

            else -> reply
        }
    }

    suspend fun search(areas: List<String>, party: StayParty): StayReply<StayResults> {
        val reply = ask { client.search(it, areas, party) }
        if (reply is StayReply.Found) remember(reply.value.stays)
        return reply
    }

    suspend fun place(id: String, party: StayParty): StayReply<StayDetails> {
        val reply = ask { client.place(it, id, party) }
        if (reply is StayReply.Found) reply.value.stay?.takeIf { it.perNight != null }?.let { remember(listOf(it)) }
        return reply
    }

    fun seen(id: String, party: StayParty): Stay? = synchronized(seen) { seen[key(id, party.checkIn, party.nights)] }

    private fun remember(stays: List<Stay>) = synchronized(seen) {
        stays.forEach { stay ->
            val key = key(stay.id, stay.checkIn, stay.nights)
            seen.remove(key)
            seen[key] = stay
        }
        while (seen.size > MAX_SEEN) seen.remove(seen.keys.first())
    }

    private fun key(id: String, checkIn: LocalDate, nights: Int) = "$id|$checkIn|$nights"

    private suspend fun <T : Any> ask(question: suspend (ServerAccess) -> T?): StayReply<T> {
        val current = settings.current()
        if (!current.usesServer) return StayReply.NoServer
        return try {
            question(current.serverAccess)?.let { StayReply.Found(it) } ?: StayReply.TooLong
        } catch (e: RemoteScraperException) {
            when (e.httpCode) {
                RemoteScraperClient.NOT_FOUND -> StayReply.OldServer

                // Areas and questions of a newer app.
                StayClient.NOT_UNDERSTOOD -> StayReply.OldServer

                StayClient.OFF -> StayReply.Off

                else -> StayReply.Failed(doctor.diagnose(e))
            }
        }
    }

    private suspend fun lastDeals(): StayDeals? {
        val deals = try {
            store.data.first()[DEALS]?.let { json.decodeFromString<StayDeals>(it) }
        } catch (_: SerializationException) {
            null
        } ?: return null
        val today = LocalDate.now(clock)
        return deals.copy(
            deals = deals.deals.filter { it.checkIn > today },
            weekends = deals.weekends.filter { it.checkIn > today },
        )
    }

    private companion object {
        const val MAX_SEEN = 600
        val DEALS = stringPreferencesKey("stay_deals")
        val json = Json { ignoreUnknownKeys = true }
    }
}
