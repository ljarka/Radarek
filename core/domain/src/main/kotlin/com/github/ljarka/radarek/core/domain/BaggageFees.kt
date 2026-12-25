package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.FlightOffer

/**
 * The user's flat cabin-bag cost per airline, both ways, less what an airline's club takes off, so that
 * bare fares can be compared fairly.
 */
data class BaggageFees(val roundTripPln: Map<String, Double>, val clubDiscountPln: Map<String, Double> = emptyMap()) {
    fun estimate(airline: String, roundTrip: Boolean): Double {
        val fee = (roundTripPln[airline] ?: 0.0) - (clubDiscountPln[airline] ?: 0.0)
        return if (roundTrip) fee else fee / 2
    }

    /** For the whole trip, each ticket by its own airline; null when the fee of any of them is not known. */
    fun estimate(offer: FlightOffer): Double? = when {
        offer.airlines.any { it !in roundTripPln } -> null
        offer.isSeparateTickets -> offer.tickets.sumOf { estimate(it.airline, roundTrip = false) }
        else -> estimate(offer.airline, offer.returnDate != null)
    }
}
