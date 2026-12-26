package com.github.ljarka.radarek.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.ljarka.radarek.core.model.DealsReport
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The newest deals from the server, to show them also when it cannot be reached. */
@Singleton
class DealsMemory @Inject constructor(private val store: DataStore<Preferences>, private val clock: Clock) {
    @Serializable
    private data class Remembered(val server: String, val report: DealsReport)

    suspend fun keep(server: String, report: DealsReport) {
        store.edit { it[KEY] = json.encodeToString(Remembered(server, report)) }
    }

    /** Null when this server has given none. Trips that have already departed are left out. */
    suspend fun last(server: String): DealsReport? {
        val text = store.data.first()[KEY] ?: return null
        val report = try {
            json.decodeFromString<Remembered>(text).takeIf { it.server == server }?.report
        } catch (_: SerializationException) {
            null
        }
        if (report?.checkedAt == null) return null
        val today = LocalDate.now(clock)
        return report.copy(
            deals = report.deals.filter { it.offer.departDate > today },
            cheapest = report.cheapest.filter { it.departDate > today },
        )
    }

    private companion object {
        val KEY = stringPreferencesKey("last_deals")
        val json = Json { ignoreUnknownKeys = true }
    }
}
