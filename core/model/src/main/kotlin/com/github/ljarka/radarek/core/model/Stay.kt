package com.github.ljarka.radarek.core.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

enum class StayKind { HOTEL, GUESTHOUSE, APARTMENT, HOUSE, FARM, HOSTEL, OTHER }

enum class StayAmenity { PARKING, POOL, SPA, PETS, KITCHEN, WIFI, FAMILY }

/** Why a stay is a deal. The rules are in docs/decisions/0014. */
enum class StayReason { BELOW_USUAL, LOWEST_YET, BELOW_SIMILAR }

/** Who sleeps somewhere and when. */
@Serializable
data class StayParty(
    @Serializable(LocalDateSerializer::class) val checkIn: LocalDate,
    val nights: Int = 2,
    val adults: Int = 2,
    /** Ages. */
    val children: List<Int> = emptyList(),
) {
    val checkOut: LocalDate get() = checkIn.plusDays(nights.toLong())
    val people: Int get() = adults + children.size
}

/** One place with its lowest price for one party. Prices are in PLN, [rating] is from 0 to 5. */
@Serializable
data class Stay(
    val id: String,
    val name: String,
    val kind: StayKind = StayKind.OTHER,
    /** The town or village. */
    val place: String,
    val lat: Double,
    val lon: Double,
    val area: String? = null,
    val rating: Double? = null,
    val reviews: Int = 0,
    val photo: String? = null,
    @Serializable(LocalDateSerializer::class) val checkIn: LocalDate,
    val nights: Int,
    /** Null only when nothing is free. */
    val total: Double? = null,
    val perNight: Double? = null,
    /** Where this price is. */
    val site: String? = null,
    val breakfast: Boolean = false,
    val freeCancellation: Boolean = false,
    val amenities: List<StayAmenity> = emptyList(),
    /** In the middle of similar places nearby; null when there are too few of them. */
    val similarPerNight: Double? = null,
    val similarCount: Int = 0,
    /** What this very stay usually costs; null until it is known for two weeks. */
    val usualPerNight: Double? = null,
    val daysSeen: Int = 0,
    val reason: StayReason? = null,
) {
    val at: GeoPoint get() = GeoPoint(lat, lon)
    val checkOut: LocalDate get() = checkIn.plusDays(nights.toLong())

    /** False for a place with live prices, which are never stored; its id says so (server/API.md). */
    val hasHistory: Boolean get() = !id.startsWith("live-")
}

/**
 * Who gives the prices. [status] is [RunStatus.BLOCKED_403] when it has refused the server's key for good.
 * Without [history] its prices are never stored, so its places cannot be watched.
 */
@Serializable
data class StaySourceState(
    val id: String,
    val name: String,
    val status: RunStatus = RunStatus.OK,
    val history: Boolean = true,
)

@Serializable
data class StayError(val status: RunStatus, val message: String)

/** The cheapest well rated place of a region for one weekend. */
@Serializable
data class StayWeekend(
    val area: String,
    @Serializable(LocalDateSerializer::class) val checkIn: LocalDate,
    val stay: Stay? = null,
)

/** What the server found by itself, for two people and the coming weekends. */
@Serializable
data class StayDeals(
    val source: StaySourceState,
    @Serializable(InstantSerializer::class) val checkedAt: Instant? = null,
    val regions: Int = 0,
    /** On how many days prices were collected, and how many are needed to say what is usual. */
    val daysCollected: Int = 0,
    val daysNeeded: Int = 14,
    val deals: List<Stay> = emptyList(),
    val weekends: List<StayWeekend> = emptyList(),
)

@Serializable
data class StayResults(
    val source: StaySourceState,
    val stays: List<Stay> = emptyList(),
    @Serializable(InstantSerializer::class) val checkedAt: Instant? = null,
    /** Set also when only a part of the questions was answered. */
    val error: StayError? = null,
    /** Who should have answered, when [source] had to do it. */
    val instead: StaySourceState? = null,
)

/** The price of one site. */
@Serializable
data class StayOffer(
    val site: String,
    val total: Double,
    val perNight: Double,
    val breakfast: Boolean = false,
    val freeCancellation: Boolean = false,
    val url: String? = null,
)

@Serializable
data class SimilarStay(val id: String, val name: String, val perNight: Double)

/**
 * The place of [StayDetails] in the source that keeps a history. [stay] is null when it was not found for sure, or when
 * the source did not answer because of [error].
 */
@Serializable
data class StayTwin(
    val source: StaySourceState,
    val stay: Stay? = null,
    val offers: List<StayOffer> = emptyList(),
    val error: StayError? = null,
)

/** One place now. [stay] is null when the source did not answer; [history] is then still there. */
@Serializable
data class StayDetails(
    val stay: Stay? = null,
    /** Cheapest first; empty when nothing is free. */
    val offers: List<StayOffer> = emptyList(),
    val photos: List<String> = emptyList(),
    val similar: List<SimilarStay> = emptyList(),
    @Serializable(InstantSerializer::class) val checkedAt: Instant? = null,
    val history: List<DayPrice> = emptyList(),
    val source: StaySourceState,
    val error: StayError? = null,
    /** Set when [source] has no history of its own; [history] is then the one of the twin. */
    val twin: StayTwin? = null,
) {
    /** The place that has the history and can be watched. */
    val known: Stay? get() = if (source.history) stay else twin?.stay
}

enum class StayWatchKind { AREA, PLACE }

/**
 * A region for all coming weekends, or one place for its dates. The server only looks at prices: [name], [photo],
 * [maxPerNight] and [enabled] matter to the phone alone.
 */
@Serializable
data class StayWatch(
    val id: String,
    val kind: StayWatchKind,
    val name: String,
    val area: String? = null,
    val minRating: Double = 0.0,
    val placeId: String? = null,
    val photo: String? = null,
    @Serializable(LocalDateSerializer::class) val checkIn: LocalDate? = null,
    val nights: Int = 2,
    val adults: Int = 2,
    val children: List<Int> = emptyList(),
    /** Notify at this price or lower; null notifies about every clear drop. */
    val maxPerNight: Double? = null,
    val enabled: Boolean = true,
) {
    fun isOver(today: LocalDate): Boolean = checkIn != null && checkIn < today

    companion object {
        fun placeId(stay: String, party: StayParty): String = "$stay|${party.checkIn}|${party.nights}"
            .plus("|${party.adults}|${party.children.joinToString("-")}").hashCode().toUInt().toString(36)

        fun areaId(area: String): String = "area-$area"
    }
}

/** What the server knows about a [StayWatch] with the same [id]. */
@Serializable
data class WatchedStay(
    val id: String,
    @Serializable(InstantSerializer::class) val checkedAt: Instant? = null,
    val stay: Stay? = null,
    val history: List<DayPrice> = emptyList(),
)

@Serializable
data class WatchedStays(val source: StaySourceState, val watches: List<WatchedStay> = emptyList())

/** A notification about a stay that was shown. */
@Serializable
data class StayAlert(
    val watchId: String,
    val title: String,
    val message: String,
    val stay: Stay,
    val adults: Int = 2,
    val children: List<Int> = emptyList(),
    @Serializable(InstantSerializer::class) val sentAt: Instant,
)
