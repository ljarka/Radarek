package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import java.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient

/** Address and key of the user's own server (`server/` in this repository). */
data class ServerAccess(val url: String, val token: String)

@Serializable
data class ServerSource(
    val id: String,
    val name: String,
    val trust: String,
    val enabled: Boolean,
    val lastStatus: RunStatus? = null,
)

@Serializable
data class ServerHealth(val version: String, val sources: List<ServerSource>)

@Serializable
data class ServerSearch(val offers: List<FlightOffer>, val runs: List<SourceRun>)

/** Prices and runs collected since a cursor. Ask again with [next] while [hasMore]. */
@Serializable
data class ServerChanges(
    val offers: List<FlightOffer>,
    val runs: List<SourceRun>,
    val next: String,
    val hasMore: Boolean = false,
)

/** [searching] means that the answer is not ready yet. */
@Serializable
private data class SearchAnswer(
    val offers: List<FlightOffer> = emptyList(),
    val runs: List<SourceRun> = emptyList(),
    val searching: Boolean = false,
)

@Serializable
private data class IdeaList(val ideas: List<Idea>)

@Serializable
private data class QueryList(val queries: List<SearchQuery>, val home: List<String>)

/** Why the server could not answer; [status] is what a source run records. */
class RemoteScraperException(val status: RunStatus, val httpCode: Int?, message: String, cause: Throwable? = null) :
    IOException(message, cause)

/** The self-hosted server as the app sees it. The API is described in server/API.md. */
interface RemoteScraperClient {
    suspend fun health(access: ServerAccess): ServerHealth

    /** Replaces the searches repeated around the clock and the [home] airports that deals are looked for from. */
    suspend fun putQueries(access: ServerAccess, queries: List<SearchQuery>, home: List<String>)

    /** Exceptionally cheap trips. A server older than version 0.4 answers with [NOT_FOUND]. */
    suspend fun deals(access: ServerAccess): DealsReport

    suspend fun route(access: ServerAccess, origin: String, destination: String): RoutePrices

    /**
     * Asks the server now. A wide search takes minutes, so the phone asks again every [ANSWER_SECONDS] until it is ready.
     * Null after [patience]: the server goes on and hands the prices over with the next [changes].
     */
    suspend fun search(access: ServerAccess, query: SearchQuery, patience: Duration = PATIENCE): ServerSearch?

    /** Sends the ideas written on this phone and returns all of them with the answers given on the server. */
    suspend fun syncIdeas(access: ServerAccess, ideas: List<Idea>): List<Idea>

    /** What the server found after [cursor]; null asks for everything it still keeps. */
    suspend fun changes(access: ServerAccess, cursor: String?): ServerChanges

    companion object {
        const val NOT_FOUND = 404
        const val ANSWER_SECONDS = 25
        val PATIENCE: Duration = 15.minutes
    }
}

class HttpRemoteScraperClient(private val http: ServerHttp) : RemoteScraperClient {
    constructor(client: OkHttpClient) : this(ServerHttp(client))

    override suspend fun health(access: ServerAccess) = http.call(access, "v1/health", ServerHealth.serializer())

    override suspend fun putQueries(access: ServerAccess, queries: List<SearchQuery>, home: List<String>) {
        http.execute(access, "v1/queries") { put(http.body(QueryList(queries, home))) }
    }

    override suspend fun deals(access: ServerAccess) = http.call(access, "v1/deals", DealsReport.serializer())

    override suspend fun route(access: ServerAccess, origin: String, destination: String) =
        http.call(access, "v1/routes/$origin/$destination", RoutePrices.serializer())

    override suspend fun search(access: ServerAccess, query: SearchQuery, patience: Duration): ServerSearch? {
        val answer = http.poll(access, "v1/search", SearchAnswer.serializer(), http.body(query), patience) {
            it.searching
        }
        return answer?.let { ServerSearch(it.offers, it.runs) }
    }

    override suspend fun syncIdeas(access: ServerAccess, ideas: List<Idea>): List<Idea> =
        http.call(access, "v1/ideas", IdeaList.serializer(), body = http.body(IdeaList(ideas))).ideas

    override suspend fun changes(access: ServerAccess, cursor: String?) = http.call(
        access,
        "v1/changes",
        ServerChanges.serializer(),
        if (cursor == null) emptyMap() else mapOf("after" to cursor),
    )
}
