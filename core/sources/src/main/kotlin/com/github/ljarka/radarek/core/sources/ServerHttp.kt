package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.RunStatus
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.KSerializer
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

/** Requests to the user's server, with errors explained in the user's language. */
class ServerHttp(client: OkHttpClient) {
    // A server before 0.5.3 does not know `wait` and answers only when the whole search is ready.
    private val http = client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.MINUTES)
        .callTimeout(5, TimeUnit.MINUTES)
        .build()

    @PublishedApi
    internal val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @PublishedApi
    internal val jsonType = "application/json".toMediaType()

    inline fun <reified T> body(value: T): RequestBody = json.encodeToString(value).toRequestBody(jsonType)

    suspend fun <T> call(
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

    suspend fun execute(
        access: ServerAccess,
        path: String,
        parameters: Map<String, String> = emptyMap(),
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

    /**
     * Asks again every [RemoteScraperClient.ANSWER_SECONDS] until the answer is not [unfinished]. Null after [patience].
     */
    suspend fun <T> poll(
        access: ServerAccess,
        path: String,
        serializer: KSerializer<T>,
        body: RequestBody,
        patience: Duration,
        unfinished: (T) -> Boolean,
    ): T? {
        val wait = mapOf("wait" to RemoteScraperClient.ANSWER_SECONDS.toString())
        val started = TimeSource.Monotonic.markNow()
        var accepted = false
        var lost = 0
        do {
            val answer = try {
                call(access, path, serializer, wait, body)
            } catch (e: RemoteScraperException) {
                // The search goes on without the phone, so a moment without a network does not end it.
                if (!accepted || e.httpCode != null || e.status != RunStatus.NETWORK_ERROR || ++lost > MAX_LOST) throw e
                delay(LOST_PAUSE)
                continue
            }
            if (!unfinished(answer)) return answer
            accepted = true
            lost = 0
        } while (started.elapsedNow() < patience)
        return null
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
            "Telefon nie może znaleźć serwera. Jeśli masz w telefonie Tailscale, sprawdź, czy jest połączony."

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
