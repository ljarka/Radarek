package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.DateRange
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Nearby
import com.github.ljarka.radarek.core.model.SearchQuery
import java.time.LocalDate

/** Whether [offer] is what [query] asks for. Applied to every source, because sources filter only roughly. */
fun SearchQuery.matches(offer: FlightOffer, today: LocalDate): Boolean {
    val dates: DateRange = departRange(today)
    return matchesTrip(offer) && offer.departDate in dates.from..dates.to
}

/** [matches] without the departure window, for prices recorded in the past. */
fun SearchQuery.matchesTrip(offer: FlightOffer): Boolean {
    val returnDate = offer.returnDate
    return offer.origin in origins &&
        (anywhere || offer.destination in destinations) &&
        (returnDate == null || offer.tripDays in tripLength) &&
        (departWeekdays.isEmpty() || offer.departDate.dayOfWeek in departWeekdays) &&
        (returnWeekdays.isEmpty() || returnDate == null || returnDate.dayOfWeek in returnWeekdays) &&
        offer.departTime in departHours &&
        offer.returnTime in returnHours &&
        (!offer.isOpenJaw || (openJaw && fitsOpenJaw(offer))) &&
        (!directOnly || offer.isDirect) &&
        (!offer.isSeparateTickets || separateTickets) &&
        (airlines.isEmpty() || airlines.containsAll(offer.airlines)) &&
        maxPricePln.let { it == null || offer.price <= it }
}

private fun SearchQuery.fitsOpenJaw(offer: FlightOffer): Boolean {
    val from = offer.returnFrom ?: offer.destination
    return (offer.returnTo ?: offer.origin) in origins &&
        (from == offer.destination || from in Nearby.of(offer.destination) || from in destinations)
}

/** An offer with everything needed to compare it. */
data class RatedOffer(
    val offer: FlightOffer,
    /** Null when the user has not said what a bag costs with this airline. */
    val baggagePln: Double?,
    val rating: DealRating,
) {
    val totalPrice: Double get() = offer.price + (baggagePln ?: 0.0)
    val dropPct: Double? get() = rating.dropPct
}

enum class OfferSort { BASE_PRICE, TOTAL_PRICE, BIGGEST_DROP }

fun List<RatedOffer>.sortedFor(sort: OfferSort): List<RatedOffer> = when (sort) {
    OfferSort.BASE_PRICE -> sortedBy { it.offer.price }

    // A price without the bag must not win with one that has it.
    OfferSort.TOTAL_PRICE -> sortedWith(compareBy({ it.baggagePln == null }, { it.totalPrice }))

    OfferSort.BIGGEST_DROP -> sortedWith(
        compareByDescending<RatedOffer> {
            it.dropPct ?: Double.NEGATIVE_INFINITY
        }.thenBy { it.offer.price },
    )
}
