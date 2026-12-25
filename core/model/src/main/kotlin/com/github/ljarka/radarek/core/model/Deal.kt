package com.github.ljarka.radarek.core.model

import java.time.Instant
import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Why a trip is a deal. The rules are in server/API.md. */
enum class DealReason {
    /** At least 30% below what the route usually costs. */
    BELOW_USUAL,

    /** The lowest price since the server started to check the route, and clearly so. */
    LOWEST_YET,

    /** Only cheap next to other destinations: the route is known too briefly to say more. */
    AMONG_CHEAPEST,
}

/** An exceptionally cheap trip that the server found without a watch rule. */
@Serializable
data class Deal(
    val offer: FlightOffer,
    val reason: DealReason,
    val usualPrice: Double? = null,
    /** On how many earlier days the route was checked. */
    val daysSeen: Int = 0,
)

/** [cheapest] is for a day without [deals]. [checkedAt] is null until the server has checked anything lately. */
@Serializable
data class DealsReport(
    @Serializable(InstantSerializer::class) val checkedAt: Instant? = null,
    val origins: List<String> = emptyList(),
    val destinations: Int = 0,
    val deals: List<Deal> = emptyList(),
    val cheapest: List<FlightOffer> = emptyList(),
)

/** The lowest price of a route on one day. */
@Serializable
data class DayPrice(@Serializable(LocalDateSerializer::class) val date: LocalDate, val price: Double)

/** How the lowest price of a route changed from day to day, and its [trips] as last seen, cheapest first. */
@Serializable
data class RoutePrices(
    val days: List<DayPrice> = emptyList(),
    /** Null until the route was checked on enough days. */
    val usualPrice: Double? = null,
    val trips: List<FlightOffer> = emptyList(),
)
