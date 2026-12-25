package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.DateRange
import com.github.ljarka.radarek.core.model.FlightOffer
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
        (!directOnly || offer.isDirect) &&
        (airlines.isEmpty() || offer.airline in airlines) &&
        maxPricePln.let { it == null || offer.price <= it }
}

/** An offer with everything needed to compare it. */
data class RatedOffer(val offer: FlightOffer, val baggagePln: Double, val median: Double?, val samples: Int) {
    val totalPrice: Double get() = offer.price + baggagePln
    val dropPct: Double? get() = median?.let { dropVsMedianPct(offer.price, it) }
}

enum class OfferSort { BASE_PRICE, TOTAL_PRICE, BIGGEST_DROP }

fun List<RatedOffer>.sortedFor(sort: OfferSort): List<RatedOffer> = when (sort) {
    OfferSort.BASE_PRICE -> sortedBy { it.offer.price }

    OfferSort.TOTAL_PRICE -> sortedBy { it.totalPrice }

    OfferSort.BIGGEST_DROP -> sortedWith(
        compareByDescending<RatedOffer> {
            it.dropPct ?: Double.NEGATIVE_INFINITY
        }.thenBy { it.offer.price },
    )
}
