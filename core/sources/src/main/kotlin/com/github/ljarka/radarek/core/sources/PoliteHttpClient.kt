package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.domain.SourceHealth
import com.github.ljarka.radarek.core.model.RunStatus
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

/** An answer, or the reason there is none. [body] is set only when [status] is [RunStatus.OK]. */
data class HttpResult(
    val status: RunStatus,
    val body: String? = null,
    val httpCode: Int? = null,
    val error: String? = null,
)

/**
 * Requests to airlines, one at a time with a random pause between them, so that a scan looks like
 * one person browsing and not like a load test. A 429 is retried once if the server asks for a
 * short wait; a 403 is never retried.
 */
class PoliteHttpClient(
    client: OkHttpClient,
    private val pauseMillis: LongRange = 700L..2_200L,
    private val random: Random = Random.Default,
) {
    private val http = client.newBuilder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()
    private val oneAtATime = Mutex()
    private var asked = false

    suspend fun get(url: HttpUrl): HttpResult = oneAtATime.withLock {
        if (asked) delay(random.nextLong(pauseMillis.first, pauseMillis.last + 1))
        asked = true
        val request = Request.Builder().url(url).header("Accept", "application/json").build()
        val first = http.newCall(request).result()
        val wait = first.retryAfterSeconds ?: DEFAULT_RETRY_SECONDS
        if (first.result.status == RunStatus.RATE_LIMITED_429 && wait <= MAX_RETRY_SECONDS) {
            delay(wait * 1_000 + random.nextLong(RETRY_JITTER_MILLIS))
            http.newCall(request).result().result
        } else {
            first.result
        }
    }

    private companion object {
        const val DEFAULT_RETRY_SECONDS = 5L
        const val MAX_RETRY_SECONDS = 15L
        const val RETRY_JITTER_MILLIS = 1_000L
    }
}

private class Answer(val result: HttpResult, val retryAfterSeconds: Long?)

private suspend fun Call.result(): Answer = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(
        object : Callback {
            override fun onFailure(call: Call, e: IOException) = continuation.resume(e.toAnswer())

            override fun onResponse(call: Call, response: Response) {
                val answer = try {
                    response.use { it.toAnswer() }
                } catch (e: IOException) {
                    e.toAnswer()
                }
                continuation.resume(answer)
            }
        },
    )
}

private fun IOException.toAnswer() =
    Answer(HttpResult(RunStatus.NETWORK_ERROR, error = message ?: javaClass.simpleName), retryAfterSeconds = null)

private fun Response.toAnswer(): Answer {
    val status = SourceHealth.statusForHttp(code)
    val result = HttpResult(
        status = status,
        body = if (status == RunStatus.OK) body.string() else null,
        httpCode = code,
        error = if (status == RunStatus.OK) null else "HTTP $code",
    )
    return Answer(result, header("Retry-After")?.toLongOrNull())
}
