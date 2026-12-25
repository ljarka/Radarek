package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.database.IdeaDao
import com.github.ljarka.radarek.core.database.IdeaEntity
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** An idea and whether the server already has it. */
data class IdeaItem(val idea: Idea, val synced: Boolean)

/** Ideas are written on the phone at any time and exchanged with the server whenever it answers. */
@Singleton
class IdeaRepository @Inject constructor(
    private val dao: IdeaDao,
    private val client: RemoteScraperClient,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    private val syncing = Mutex()

    val ideas: Flow<List<IdeaItem>> = dao.observeAll().map { rows ->
        rows.filterNot { it.deleted }.map { IdeaItem(it.toModel(), it.synced) }
    }

    suspend fun add(text: String) {
        val idea = Idea(id = UUID.randomUUID().toString(), text = text.trim(), createdAt = clock.instant())
        dao.put(listOf(idea.toEntity(synced = false)))
    }

    suspend fun remove(idea: Idea) = dao.put(listOf(idea.copy(deleted = true).toEntity(synced = false)))

    /** False when there is no server or it did not answer; the ideas then wait for the next try. */
    suspend fun sync(): Boolean = syncing.withLock {
        val current = settings.current()
        if (current.serverUrl.isBlank()) return false
        val waiting = dao.all().filterNot { it.synced }
        val answer = try {
            client.syncIdeas(current.serverAccess, waiting.map { it.toModel() })
        } catch (_: RemoteScraperException) {
            return false
        }
        waiting.filter { it.deleted }.forEach { dao.delete(it.id) }
        // Something may have been written or removed during the call: that is newer than the answer.
        val changedMeanwhile = dao.all().filterNot { it.synced }.map { it.id }.toSet() - waiting.map { it.id }.toSet()
        dao.put(answer.filter { !it.deleted && it.id !in changedMeanwhile }.map { it.toEntity(synced = true) })
        true
    }

    private fun Idea.toEntity(synced: Boolean) = IdeaEntity(
        id = id,
        text = text,
        status = status.name,
        reply = reply,
        createdAt = createdAt.toEpochMilli(),
        deleted = deleted,
        synced = synced,
    )

    private fun IdeaEntity.toModel() = Idea(
        id = id,
        text = text,
        status = IdeaStatus.valueOf(status),
        reply = reply,
        createdAt = Instant.ofEpochMilli(createdAt),
        deleted = deleted,
    )
}
