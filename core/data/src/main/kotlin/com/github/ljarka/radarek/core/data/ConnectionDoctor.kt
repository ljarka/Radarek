package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.withTimeoutOrNull

/** The last check of the watched trips did not reach the server. */
data class ServerOutage(val broken: BrokenConnection, val at: Instant)

/** Tells "no connection" from "no flights", finds where the connection breaks and waits until it is back. */
@Singleton
class ConnectionDoctor @Inject constructor(
    private val connectivity: Connectivity,
    private val client: RemoteScraperClient,
    private val settings: SettingsRepository,
    private val runs: SourceRunRepository,
    private val clock: Clock,
) {
    /** Null without a problem, or when it is over; without internet too, because that is said once for the whole app. */
    val outage: Flow<ServerOutage?> =
        combine(settings.settings, runs.latest, connectivity.online) { settings, latest, online ->
            val run = latest[SelfHostedSearchRepository.SERVER.id]?.takeIf { settings.usesServer && online }
            run?.let { diagnose(listOf(it)) }?.let { ServerOutage(it, run.ranAt) }
        }.distinctUntilChanged()

    /** Null when at least one source answered, also with no flights. */
    suspend fun diagnose(runs: List<SourceRun>): BrokenConnection? {
        val server = runs.find { it.sourceId == SelfHostedSearchRepository.SERVER.id }
        return when {
            runs.isEmpty() || runs.any { !it.status.isFailure } -> null

            server != null -> BrokenConnection(server.serverProblem(), server.errorMessage)

            // The server has said that its sources are silent, so the way to the server works.
            settings.current().usesServer -> BrokenConnection(ConnectionProblem.SOURCES_SILENT)

            else -> BrokenConnection(sourcesProblem(runs), throughServer = false)
        }
    }

    fun diagnose(e: RemoteScraperException): BrokenConnection =
        BrokenConnection(e.toRun(clock).serverProblem(), e.message)

    private fun SourceRun.serverProblem(): ConnectionProblem = when {
        status == RunStatus.BLOCKED_403 -> ConnectionProblem.SERVER_REFUSES_KEY
        status == RunStatus.PARSE_ERROR || httpCode != null -> ConnectionProblem.SERVER_FAILED
        !connectivity.online.value -> ConnectionProblem.NO_INTERNET
        else -> ConnectionProblem.SERVER_SILENT
    }

    private fun sourcesProblem(runs: List<SourceRun>) =
        if (!connectivity.online.value && runs.any { it.status == RunStatus.NETWORK_ERROR }) {
            ConnectionProblem.NO_INTERNET
        } else {
            ConnectionProblem.SOURCES_SILENT
        }

    /**
     * Answers of [ask], which is repeated each time the connection returns, until nothing is [broken].
     * Waits only while [seen], so that nothing is asked for a screen that nobody looks at.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun <T> untilConnected(
        seen: Flow<Boolean> = flowOf(true),
        broken: (T) -> BrokenConnection?,
        ask: suspend () -> T,
    ): Flow<T> = flow {
        var pause = FIRST_PAUSE
        var problem: BrokenConnection?
        do {
            val answer = ask()
            emit(answer)
            problem = broken(answer)
            if (problem != null) {
                val now = problem.problem
                seen.distinctUntilChanged().mapLatest { if (it) recovery(now, pause) else false }.first { it }
                pause = minOf(pause * 2, LONGEST_PAUSE)
            }
        } while (problem != null)
    }

    /** Returns true when it makes sense to ask again. Never for what only the user or the airline can change. */
    private suspend fun recovery(problem: ConnectionProblem, firstPause: Duration): Boolean = when (problem) {
        ConnectionProblem.NO_INTERNET -> connectivity.online.first { it }

        ConnectionProblem.SERVER_SILENT, ConnectionProblem.SERVER_FAILED -> {
            var pause = firstPause
            do {
                // A new network is a reason to try at once.
                withTimeoutOrNull(pause) { connectivity.online.drop(1).first { it } }
                pause = minOf(pause * 2, LONGEST_PAUSE)
            } while (!serverAnswers())
            true
        }

        ConnectionProblem.SERVER_REFUSES_KEY, ConnectionProblem.SOURCES_SILENT -> awaitCancellation()
    }

    /** Asks for its health, so that a server which is just back is not given a whole search only to try it. */
    private suspend fun serverAnswers(): Boolean = try {
        client.health(settings.current().serverAccess)
        true
    } catch (_: RemoteScraperException) {
        false
    }

    private companion object {
        val FIRST_PAUSE = 10.seconds
        val LONGEST_PAUSE = 2.minutes
    }
}
