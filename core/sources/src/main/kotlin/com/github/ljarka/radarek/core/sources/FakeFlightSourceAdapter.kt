package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.domain.matches
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.model.Nearby
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceResult
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.model.TripRequest
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * TEST DATA, not prices. Makes up plausible trips so the whole app can be tried without any airline.
 * It is the only source while "Dane testowe" is on, so its numbers never mix with real ones.
 */
class FakeFlightSourceAdapter(private val clock: Clock) : FlightSourceAdapter {
    override val info =
        SourceInfo(SourceIds.FAKE, "Dane testowe", SourceTrust.TEST_DATA, AIRLINES.toSet(), supportsAnywhere = true)

    override fun bookingUrl(trip: TripRequest): String = BookingLinks.googleFlights(trip)

    override suspend fun search(query: SearchQuery): SourceResult {
        val now = clock.instant()
        val offers = offersAt(query, now)
        val status = if (offers.isEmpty()) RunStatus.EMPTY else RunStatus.OK
        return SourceResult(offers, SourceRun(SourceIds.FAKE, status, offers.size, ranAt = now))
    }

    /** Made-up earlier readings of [offer], so that charts and medians have something to show. */
    fun pastPrices(offer: FlightOffer): List<FlightOffer> {
        val random = Random(offer.offerKey.hashCode())
        return (PAST_READINGS downTo 1).map { step ->
            offer.copy(
                price = (offer.price * random.nextDouble(0.95, 1.55)).roundToInt().toDouble(),
                fetchedAt = offer.fetchedAt.minusSeconds(
                    step * PAST_STEP_SECONDS + random.nextLong(PAST_STEP_SECONDS / 2),
                ),
            )
        }
    }

    private fun offersAt(query: SearchQuery, moment: Instant): List<FlightOffer> {
        val today = LocalDate.now(clock)
        val range = query.departRange(today)
        val destinations = query.destinations.ifEmpty { DESTINATIONS }
        val hour = moment.epochSecond / SECONDS_PER_HOUR
        return query.origins.flatMap { origin ->
            destinations.filter { it != origin }.flatMap { destination ->
                val route = Random((origin + destination).hashCode())
                val airline = AIRLINES.random(route)
                val usual = route.nextInt(USUAL_PRICES.first, USUAL_PRICES.last)
                generateSequence(range.from) { it.plusDays(1) }.takeWhile { it <= range.to }
                    .flatMap { depart -> query.tripLength.map { depart to depart.plusDays(it.toLong()) } }
                    .map { (depart, back) ->
                        val trip = Random((origin + destination + depart + back).hashCode())
                        FlightOffer(
                            sourceId = SourceIds.FAKE,
                            airline = airline,
                            origin = origin,
                            destination = destination,
                            departDate = depart,
                            returnDate = back,
                            departTime = LocalTime.of(trip.nextInt(6, 21), trip.nextInt(12) * 5),
                            returnTime = LocalTime.of(trip.nextInt(6, 22), trip.nextInt(12) * 5),
                            stops = if (airline == "LO" && trip.nextInt(4) == 0) 1 else 0,
                            price = price(usual, trip.nextDouble(0.75, 1.35), Random(hour * 31 + trip.nextInt())),
                            bookingUrl = BookingLinks.googleFlights(TripRequest(origin, destination, depart, back)),
                            fetchedAt = moment,
                        )
                    }
                    .filter { query.matches(it, today) }
                    .sortedBy { it.price }
                    .take(OFFERS_PER_ROUTE)
                    .toList()
                    .let {
                        if (query.openJaw) it + it.take(1).mapNotNull { trip -> trip.backAnotherWay(query) } else it
                    }
            }
        }
    }

    private fun FlightOffer.backAnotherWay(query: SearchQuery): FlightOffer? {
        val from = Nearby.of(destination).firstOrNull()
        val to = query.origins.firstOrNull { it != origin }
        return copy(
            returnFrom = from,
            returnTo = to,
            returnBookingUrl = bookingUrl,
            price = (price * 0.9).roundToInt().toDouble(),
        ).takeIf { it.isOpenJaw }
    }

    /** The usual price with some noise, and about one time in twelve a real bargain. */
    private fun price(usual: Int, trip: Double, moment: Random): Double {
        val bargain = if (moment.nextInt(12) == 0) 0.6 else 1.0
        return (usual * trip * moment.nextDouble(0.9, 1.1) * bargain).roundToInt().toDouble()
    }

    private companion object {
        const val SECONDS_PER_HOUR = 3_600
        const val PAST_READINGS = 18
        const val PAST_STEP_SECONDS = 3L * 24 * 3_600
        const val OFFERS_PER_ROUTE = 4
        val USUAL_PRICES = 190..620
        val AIRLINES = listOf("FR", "W6", "LO")
        val DESTINATIONS = listOf("BCN", "AGP", "MLA", "BGY", "FCO", "ATH", "LIS", "PMI")
    }
}
