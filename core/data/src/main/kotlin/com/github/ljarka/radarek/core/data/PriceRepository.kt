package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.database.PriceHistoryDao
import com.github.ljarka.radarek.core.database.PriceHistoryEntity
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.domain.PriceStats
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.domain.matchesTrip
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.model.TripRequest
import com.github.ljarka.radarek.core.model.WatchRule
import java.time.Clock
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/** The price history: records every price and answers questions about it. */
@Singleton
class PriceRepository @Inject constructor(
    private val dao: PriceHistoryDao,
    private val settings: SettingsRepository,
    private val clock: Clock,
) {
    suspend fun record(offers: List<FlightOffer>) {
        val baggage = settings.current().baggage
        dao.insertAll(offers.map { it.toEntity(baggage.estimate(it)) })
    }

    /** Saves a price that the user saw on the airline's page. */
    suspend fun recordManual(trip: TripRequest, airline: String, pricePln: Double, bookingUrl: String): FlightOffer {
        val offer = FlightOffer(
            sourceId = SourceIds.MANUAL,
            airline = airline,
            origin = trip.origin,
            destination = trip.destination,
            departDate = trip.departDate,
            returnDate = trip.returnDate,
            price = pricePln,
            bookingUrl = bookingUrl,
            fetchedAt = clock.instant(),
        )
        record(listOf(offer))
        return offer
    }

    /** The cheapest reading per flight, with baggage and the median of its route. */
    suspend fun rate(offers: List<FlightOffer>): List<RatedOffer> {
        val current = settings.current()
        val medians = mutableMapOf<List<Any>, List<Double>>()
        return offers.sortedBy { it.price }.distinctBy { it.offerKey }.map { offer ->
            val prices = medians.getOrPut(listOf(offer.origin, offer.destination, offer.tripDays, offer.isTestData)) {
                routeHistory(offer, before = Instant.MAX, withBaggage = false)
            }
            RatedOffer(
                offer = offer,
                baggagePln = current.baggage.estimate(offer),
                rating = DealRating.of(offer.price, prices, current.minSamples),
            )
        }
    }

    suspend fun rateOne(offer: FlightOffer): RatedOffer = rate(listOf(offer)).single()

    /** Prices of the offer's route and trip length in the median window, read before [before]. */
    suspend fun routeHistory(offer: FlightOffer, before: Instant, withBaggage: Boolean): List<Double> {
        val baggage = settings.current().baggage
        val since = (clock.instant() - PriceStats.MEDIAN_WINDOW).toEpochMilli()
        return dao.routePrices(offer.origin, offer.destination, offer.tripDays, since, offer.isTestData)
            .filter { Instant.ofEpochMilli(it.fetchedAt) < before }
            .map { it.pricePln + if (withBaggage) baggage.estimate(it.airline, it.returnDate != null) else 0.0 }
    }

    suspend fun latest(offerKey: String): FlightOffer? = dao.latest(offerKey)?.toModel()

    fun observeOffer(offerKey: String): Flow<List<FlightOffer>> =
        dao.observeOffer(offerKey).map { rows -> rows.map(PriceHistoryEntity::toModel) }.flowOn(Dispatchers.Default)

    /** The cheapest matching price in each hour in which the rule's routes were checked. */
    fun observeRule(rule: WatchRule): Flow<RuleHistory> {
        val query = rule.toQuery()
        return combine(settings.settings, observeRoutes(rule)) { settings, offers ->
            val matching = offers.filter { query.matchesTrip(it) }
            val price: (FlightOffer) -> Double =
                if (rule.includeBaggageInAlert) settings.baggage::totalPrice else FlightOffer::price
            RuleHistory(
                points = matching.groupBy { it.fetchedAt.truncatedTo(ChronoUnit.HOURS) }
                    .map { (hour, seen) -> PricePoint(hour, seen.minOf(price)) },
                cheapest = matching.minByOrNull(price),
            )
        }.flowOn(Dispatchers.Default)
    }

    private fun observeRoutes(rule: WatchRule): Flow<List<FlightOffer>> {
        val since = (clock.instant() - PriceStats.MEDIAN_WINDOW).toEpochMilli()
        return settings.settings.map { it.testData }.flatMapLatestDistinct { test ->
            dao.observeFrom(rule.origins, since, test).map { rows -> rows.map(PriceHistoryEntity::toModel) }
        }
    }
}

data class RuleHistory(val points: List<PricePoint>, val cheapest: FlightOffer?)
