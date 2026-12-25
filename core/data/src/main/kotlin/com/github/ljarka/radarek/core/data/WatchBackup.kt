package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.WatchRule
import javax.inject.Inject
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Watch rules as a JSON file the user can keep, edit and load again. */
class WatchBackup @Inject constructor(private val watches: WatchRepository) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    suspend fun export(): String = json.encodeToString(
        File(
            watches = watches.all().map {
                it.copy(id = 0, lastCheckedAt = null, lastStatus = null)
            },
        ),
    )

    /** Adds the rules from [text], skipping those already there. Returns how many were added, null if the file is not ours or a rule makes no sense. */
    suspend fun import(text: String): Int? {
        val file = try {
            json.decodeFromString<File>(text)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val known = watches.all().map { it.settingsOnly() }.toSet()
        if (!file.watches.all { it.makesSense() }) return null
        val new = file.watches.map { it.copy(id = 0, lastCheckedAt = null, lastStatus = null) }
            .distinctBy { it.settingsOnly() }
            .filter { it.settingsOnly() !in known }
        new.forEach { watches.save(it) }
        return new.size
    }

    /** The file may be edited by hand, and the screens rely on these. */
    private fun WatchRule.makesSense(): Boolean = origins.isNotEmpty() &&
        (origins + destinations).all { Places.airportCode(it) == it } &&
        tripDays.isNotEmpty() && tripDays.all { it in 0..MAX_STAY_DAYS } &&
        departHours.isValid && returnHours.isValid && monthsAhead in 1..MAX_MONTHS && maxPricePln > 0 &&
        cooldownHours >= 0

    /** Two rules that differ only in being paused are the same rule. */
    private fun WatchRule.settingsOnly() = copy(id = 0, lastCheckedAt = null, lastStatus = null, enabled = true)

    @Serializable
    private data class File(val version: Int = 1, val watches: List<WatchRule>)

    private companion object {
        const val MAX_STAY_DAYS = 365
        const val MAX_MONTHS = 12
    }
}
