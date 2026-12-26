package com.github.ljarka.radarek.core.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** How far a source can be trusted. Shown next to every source in the app. */
enum class SourceTrust {
    /** Checked against a real, current answer of the airline. */
    VERIFIED,

    /** Written from public descriptions of the endpoint; not confirmed on a real answer yet. */
    EXPERIMENTAL,

    /** No automatic prices: only opens the airline's page. */
    DEEP_LINK_ONLY,

    /** Generated prices for trying the app out. */
    TEST_DATA,
}

data class SourceInfo(
    val id: String,
    val name: String,
    val trust: SourceTrust,
    /** IATA airline codes this source covers; empty for a search engine that covers many. */
    val airlines: Set<String> = emptySet(),
    val supportsAnywhere: Boolean = false,
)

enum class RunStatus {
    OK,
    EMPTY,
    BLOCKED_403,
    RATE_LIMITED_429,
    NETWORK_ERROR,
    PARSE_ERROR,

    /** Only in the app: the server goes on with a long search and its answer comes later. */
    STILL_SEARCHING,
    ;

    val isFailure: Boolean get() = this != OK && this != EMPTY && this != STILL_SEARCHING
}

/** The outcome of one run of one source. Sources report problems here, they do not throw them. */
@Serializable
data class SourceRun(
    val sourceId: String,
    val status: RunStatus,
    val offersFound: Int = 0,
    val httpCode: Int? = null,
    val errorMessage: String? = null,
    @Serializable(InstantSerializer::class) val ranAt: Instant,
    val durationMs: Long = 0,
)

data class SourceResult(val offers: List<FlightOffer>, val run: SourceRun)

/** A route on given dates, enough to open an airline's search page. */
data class TripRequest(
    val origin: String,
    val destination: String,
    val departDate: LocalDate,
    val returnDate: LocalDate?,
    val passengers: Int = 1,
)

/** One interchangeable source of flights. Implementations live in `:core:sources`. */
interface FlightSourceAdapter {
    val info: SourceInfo

    /** Searches the source. Never called for [SourceTrust.DEEP_LINK_ONLY] sources. */
    suspend fun search(query: SearchQuery): SourceResult

    /** The airline's own search page for this trip. */
    fun bookingUrl(trip: TripRequest): String
}
