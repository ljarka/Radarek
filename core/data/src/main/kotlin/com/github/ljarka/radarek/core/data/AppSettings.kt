package com.github.ljarka.radarek.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.github.ljarka.radarek.core.domain.AlertEvaluator
import com.github.ljarka.radarek.core.domain.BaggageFees
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.SearchPreset
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.sources.ServerAccess
import java.time.DayOfWeek
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

@Serializable
data class AppSettings(
    val scanIntervalHours: Int = 6,
    val wifiOnly: Boolean = false,
    /** Notify about exceptional deals that the server finds without a rule. */
    val exceptionalDeals: Boolean = true,
    /** While on, [com.github.ljarka.radarek.core.sources.FakeFlightSourceAdapter] is the only source. */
    val testData: Boolean = false,
    val disabledSources: Set<String> = emptySet(),
    /** Rough starting values for a cabin bag both ways; the user is asked to set their own. */
    val baggageRoundTripPln: Map<String, Double> = mapOf("FR" to 200.0, "W6" to 220.0, "LO" to 0.0),
    /** What a paid club takes off a return trip; the user types in what the airline shows. */
    val clubDiscountPln: Map<String, Double> = mapOf("W6" to 0.0),
    val minSamples: Int = AlertEvaluator.DEFAULT_MIN_SAMPLES,
    val dynamicColor: Boolean = false,
    val homeAirports: List<String> = listOf("POZ", "WAW", "WMI", "BER"),
    val presets: List<SearchPreset> = listOf(
        SearchPreset("Dokądkolwiek", SearchQuery()),
        SearchPreset(
            "Weekend dokądkolwiek",
            SearchQuery(
                minTripDays = 2,
                maxTripDays = 4,
                departWeekdays = setOf(DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY),
                returnWeekdays = setOf(DayOfWeek.SUNDAY, DayOfWeek.MONDAY),
            ),
        ),
    ),
    val airportGroups: List<AirportGroup> = listOf(
        AirportGroup(
            "Ciepła Europa",
            listOf("BCN", "AGP", "ALC", "PMI", "MLA", "ATH", "LIS", "FAO", "CTA", "PMO", "LCA"),
        ),
    ),
    val dataMode: DataMode = DataMode.ON_DEVICE,
    val serverUrl: String = "",
    val serverToken: String = "",
    /** Where the last download from the server ended. */
    val serverCursor: String? = null,
) {
    val baggage: BaggageFees get() = BaggageFees(baggageRoundTripPln, clubDiscountPln)

    /** The server does the searching and the phone only collects; options of searching on the phone have no effect. */
    val serverOn: Boolean get() = dataMode == DataMode.SELF_HOSTED && serverUrl.isNotBlank()
    val serverAccess: ServerAccess get() = ServerAccess(serverUrl, serverToken)
}

/** All settings as one JSON value in DataStore, so a new field needs only a default. */
@Singleton
class SettingsRepository @Inject constructor(private val store: DataStore<Preferences>) {
    val settings: Flow<AppSettings> = store.data.map { read(it) }.distinctUntilChanged()

    suspend fun current(): AppSettings = settings.first()

    suspend fun update(change: (AppSettings) -> AppSettings) {
        store.edit { it[KEY] = json.encodeToString(change(read(it))) }
    }

    private fun read(preferences: Preferences): AppSettings {
        val text = preferences[KEY] ?: return AppSettings()
        return try {
            json.decodeFromString<AppSettings>(text)
        } catch (_: SerializationException) {
            AppSettings()
        }
    }

    private companion object {
        val KEY = stringPreferencesKey("settings")
        val json = Json { ignoreUnknownKeys = true }
    }
}
