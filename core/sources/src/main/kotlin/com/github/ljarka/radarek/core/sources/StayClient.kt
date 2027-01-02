package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayError
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.model.StaySourceState
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.WatchedStays
import java.time.Instant
import kotlin.time.Duration.Companion.minutes
import kotlinx.serialization.Serializable

/**
 * Places to stay as the user's server sees them (server/API.md). A server from before them answers with
 * [RemoteScraperClient.NOT_FOUND], one without a source of stays with [OFF].
 */
interface StayClient {
    suspend fun deals(access: ServerAccess): StayDeals

    /** Null when the server needs too long. */
    suspend fun search(access: ServerAccess, areas: List<String>, party: StayParty): StayResults?

    suspend fun place(access: ServerAccess, id: String, party: StayParty): StayDetails

    /** Replaces everything that the server looks after. */
    suspend fun putWatches(access: ServerAccess, watches: List<StayWatch>)

    suspend fun watched(access: ServerAccess): WatchedStays

    companion object {
        const val OFF = 409
        const val NOT_UNDERSTOOD = 400
    }
}

@Serializable
private data class StayQuestion(
    val areas: List<String>,
    val checkIn: String,
    val nights: Int,
    val adults: Int,
    val children: List<Int>,
)

/** [source] is missing while the server still searches. */
@Serializable
private data class StayAnswer(
    val searching: Boolean = false,
    val source: StaySourceState = StaySourceState("", "", RunStatus.OK),
    val stays: List<Stay> = emptyList(),
    val checkedAt: String? = null,
    val error: StayError? = null,
    val instead: StaySourceState? = null,
)

@Serializable
private data class WatchList(val watches: List<StayWatch>)

class HttpStayClient(private val http: ServerHttp) : StayClient {
    override suspend fun deals(access: ServerAccess) = http.call(access, "v1/stays/deals", StayDeals.serializer())

    override suspend fun search(access: ServerAccess, areas: List<String>, party: StayParty): StayResults? {
        val question =
            StayQuestion(areas, party.checkIn.toString(), party.nights, party.adults, party.children)
        val answer = http.poll(
            access,
            "v1/stays/search",
            StayAnswer.serializer(),
            http.body(question),
            PATIENCE,
        ) { it.searching } ?: return null
        return StayResults(
            answer.source,
            answer.stays,
            answer.checkedAt?.let(Instant::parse),
            answer.error,
            answer.instead,
        )
    }

    override suspend fun place(access: ServerAccess, id: String, party: StayParty) =
        http.call(access, "v1/stays/places/$id", StayDetails.serializer(), body = http.body(party))

    override suspend fun putWatches(access: ServerAccess, watches: List<StayWatch>) {
        http.execute(access, "v1/stays/watches") { put(http.body(WatchList(watches))) }
    }

    override suspend fun watched(access: ServerAccess) =
        http.call(access, "v1/stays/watched", WatchedStays.serializer())

    private companion object {
        val PATIENCE = 4.minutes
    }
}
