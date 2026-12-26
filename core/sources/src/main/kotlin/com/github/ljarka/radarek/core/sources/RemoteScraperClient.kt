package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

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

class HttpRemoteScraperClient(client: OkHttpClient) : RemoteScraperClient {
    // A server before 0.5.3 does not know `wait` and answers only when the whole search is ready.
    private val http = client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.MINUTES)
        .callTimeout(5, TimeUnit.MINUTES)
        .build()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }
    private val jsonType = "application/json".toMediaType()

    override suspend fun health(access: ServerAccess) = call(access, "v1/health", ServerHealth.serializer())

    override suspend fun putQueries(access: ServerAccess, queries: List<SearchQuery>, home: List<String>) {
        val body = json.encodeToString(QueryList(queries, home)).toRequestBody(jsonType)
        execute(access, "v1/queries", emptyMap()) { put(body) }
    }

    override suspend fun deals(access: ServerAccess) = call(access, "v1/deals", DealsReport.serializer())

    override suspend fun route(access: ServerAccess, origin: String, destination: String) =
        call(access, "v1/routes/$origin/$destination", RoutePrices.serializer())

    override suspend fun search(access: ServerAccess, query: SearchQuery, patience: Duration): ServerSearch? {
        val body = json.encodeToString(query).toRequestBody(jsonType)
        val wait = mapOf("wait" to RemoteScraperClient.ANSWER_SECONDS.toString())
        val started = TimeSource.Monotonic.markNow()
        var accepted = false
        var lost = 0
        do {
            val answer = try {
                call(access, "v1/search", SearchAnswer.serializer(), wait, body)
            } catch (e: RemoteScraperException) {
                // The search goes on without the phone, so a moment without a network does not end it.
                if (!accepted || e.httpCode != null || e.status != RunStatus.NETWORK_ERROR || ++lost > MAX_LOST) throw e
                delay(LOST_PAUSE)
                continue
            }
            if (!answer.searching) return ServerSearch(answer.offers, answer.runs)
            accepted = true
            lost = 0
        } while (started.elapsedNow() < patience)
        return null
    }

    override suspend fun syncIdeas(access: ServerAccess, ideas: List<Idea>): List<Idea> {
        val body = json.encodeToString(IdeaList(ideas)).toRequestBody(jsonType)
        return call(access, "v1/ideas", IdeaList.serializer(), body = body).ideas
    }

    override suspend fun changes(access: ServerAccess, cursor: String?) = call(
        access,
        "v1/changes",
        ServerChanges.serializer(),
        if (cursor == null) emptyMap() else mapOf("after" to cursor),
    )

    private suspend fun <T> call(
        access: ServerAccess,
        path: String,
        serializer: KSerializer<T>,
        parameters: Map<String, String> = emptyMap(),
        body: RequestBody? = null,
    ): T {
        val text = execute(access, path, parameters) { if (body != null) post(body) }
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            throw RemoteScraperException(RunStatus.PARSE_ERROR, null, "Niezrozumiała odpowiedź serwera", e)
        }
    }

    private suspend fun execute(
        access: ServerAccess,
        path: String,
        parameters: Map<String, String>,
        method: Request.Builder.() -> Unit,
    ): String {
        // OkHttp throws for anything else in a header.
        if (access.token.any { it !in ' '..'~' }) {
            throw RemoteScraperException(RunStatus.BLOCKED_403, null, "Klucz ma znak, którego klucze serwera nie mają")
        }
        val request = Request.Builder()
            .url(url(access, path, parameters))
            .header("Authorization", "Bearer ${access.token}")
            .apply(method)
            .build()
        val (code, body) = try {
            http.newCall(request).await()
        } catch (e: IOException) {
            throw RemoteScraperException(RunStatus.NETWORK_ERROR, null, explain(e), e)
        }
        if (code !in SUCCESS) throw failure(code)
        return body
    }

    /** Status and body. Cancelling the coroutine ends the call at once, because a search may take minutes. */
    private suspend fun Call.await(): Pair<Int, String> = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { cancel() }
        enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) = continuation.resumeWithException(e)

                override fun onResponse(call: Call, response: Response) {
                    val answer = try {
                        response.use { it.code to it.body.string() }
                    } catch (e: IOException) {
                        return continuation.resumeWithException(e)
                    }
                    continuation.resume(answer)
                }
            },
        )
    }

    /** For the user, so without the system's own English words; those stay in the cause. */
    private fun explain(e: IOException): String = when (e) {
        is UnknownHostException ->
            "Telefon nie może znaleźć serwera. Sprawdź internet, a jeśli masz w telefonie Tailscale, czy jest połączony."

        is ConnectException -> "Serwer nie przyjmuje połączeń. Sprawdź, czy jest włączony."

        is InterruptedIOException -> "Serwer nie odpowiedział na czas."

        is SSLException -> "Nie udało się bezpiecznie połączyć z serwerem. Sprawdź jego adres w Ustawieniach."

        else -> "Połączenie z serwerem zostało przerwane."
    }

    private fun failure(code: Int): RemoteScraperException = when (code) {
        401 -> RemoteScraperException(RunStatus.BLOCKED_403, code, "Serwer odrzucił klucz dostępu")
        else -> RemoteScraperException(RunStatus.NETWORK_ERROR, code, "Serwer odpowiedział błędem HTTP $code")
    }

    private fun url(access: ServerAccess, path: String, parameters: Map<String, String>): HttpUrl {
        val base = access.url.trim().trimEnd('/').let { if ("://" in it) it else "http://$it" }.toHttpUrlOrNull()
            ?: throw RemoteScraperException(RunStatus.NETWORK_ERROR, null, "Nieprawidłowy adres serwera")
        return base.newBuilder().addPathSegments(path)
            .apply { parameters.forEach { (name, value) -> addQueryParameter(name, value) } }
            .build()
    }

    private companion object {
        val SUCCESS = 200..299
        const val MAX_LOST = 5
        val LOST_PAUSE = 3.seconds
    }
}
