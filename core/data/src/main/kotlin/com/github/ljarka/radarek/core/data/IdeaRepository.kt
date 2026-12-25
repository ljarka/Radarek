package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.database.IdeaDao
import com.github.ljarka.radarek.core.database.IdeaEntity
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import com.github.ljarka.radarek.core.sources.ServerAccess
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
        val idea =
            Idea(
                id = UUID.randomUUID().toString(),
                text = text.trim().take(Idea.MAX_LENGTH),
                createdAt = clock.instant(),
            )
        dao.put(listOf(idea.toEntity(synced = false)))
    }

    suspend fun remove(idea: Idea) = dao.put(listOf(idea.copy(deleted = true).toEntity(synced = false)))

    /** False when there is no server or it did not answer; the ideas then wait for the next try. */
    suspend fun sync(): Boolean = syncing.withLock {
        val access = settings.current().takeIf { it.serverUrl.isNotBlank() }?.serverAccess ?: return false
        try {
            // A server that lacks ideas already sent is a new one: it gets them in a second round.
            if (exchange(access)) exchange(access)
            true
        } catch (_: RemoteScraperException) {
            false
        }
    }

    /** Sends what waits and takes over the answer. True when the server turned out not to have some of the ideas. */
    private suspend fun exchange(access: ServerAccess): Boolean {
        val waiting = dao.all().filterNot { it.synced }
        val answer = client.syncIdeas(access, waiting.map { it.toModel() }).filterNot { it.deleted }
        // Something may have been written or removed during the call: that is newer than the answer.
        val now = dao.all()
        val changedMeanwhile = now.filter { !it.synced && it !in waiting }.map { it.id }.toSet()
        waiting.filter { it.deleted }.forEach { dao.delete(it.id) }
        dao.put(answer.filter { it.id !in changedMeanwhile }.map { it.toEntity(synced = true) })
        val onServer = answer.map { it.id }.toSet()
        val missing = now.filter { it.synced && it.id !in onServer }
        dao.put(missing.map { it.copy(synced = false) })
        return missing.isNotEmpty()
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
