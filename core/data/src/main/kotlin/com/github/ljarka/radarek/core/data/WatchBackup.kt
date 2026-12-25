package com.github.ljarka.radarek.core.data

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

    /** Adds the rules from [text], skipping those already there. Returns how many were added, null if the file is not ours. */
    suspend fun import(text: String): Int? {
        val file = try {
            json.decodeFromString<File>(text)
        } catch (_: SerializationException) {
            return null
        } catch (_: IllegalArgumentException) {
            return null
        }
        val known = watches.all().map { it.settingsOnly() }.toSet()
        val new = file.watches.map { it.settingsOnly() }.distinct().filter { it !in known }
        new.forEach { watches.save(it) }
        return new.size
    }

    private fun WatchRule.settingsOnly() = copy(id = 0, lastCheckedAt = null, lastStatus = null, enabled = true)

    @Serializable
    private data class File(val version: Int = 1, val watches: List<WatchRule>)
}
