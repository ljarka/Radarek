package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.database.HistoryPrice
import com.github.ljarka.radarek.core.database.HourlyLow
import com.github.ljarka.radarek.core.database.PriceHistoryDao
import com.github.ljarka.radarek.core.database.PriceHistoryEntity
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.LimitSuggestion
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.domain.PriceStats
import com.github.ljarka.radarek.core.domain.RatedOffer
import com.github.ljarka.radarek.core.domain.matches
import com.github.ljarka.radarek.core.domain.usualPrice
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.model.TripRequest
import com.github.ljarka.radarek.core.model.WatchRule
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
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
        dao.insertAll(offers.map { it.toEntity(baggage.estimate(it) ?: 0.0) })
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

    /** The same for a flight already known, so that the price joins its history. */
    suspend fun recordManual(offer: FlightOffer, pricePln: Double) = record(
        listOf(
            offer.copy(
                sourceId = SourceIds.MANUAL,
                price = pricePln,
                originalPrice = null,
                originalCurrency = null,
                foundOn = null,
                fetchedAt = clock.instant(),
            ),
        ),
    )

    /** The cheapest reading per flight, with baggage and the median of its route. */
    suspend fun rate(offers: List<FlightOffer>): List<RatedOffer> {
        val current = settings.current()
        val histories = mutableMapOf<List<Any>, List<HistoryPrice>>()
        return offers.sortedBy { it.price }.distinctBy { it.offerKey }.map { offer ->
            val history = histories.getOrPut(
                listOf(offer.origin, offer.destination, offer.tripDays, offer.isTestData),
            ) {
                routePrices(offer)
            }
            RatedOffer(
                offer = offer,
                baggagePln = current.baggage.estimate(offer),
                rating = DealRating.of(
                    price = offer.price,
                    history = history.map { it.pricePln },
                    neededSamples = current.minSamples,
                    daysSeen = history.distinctBy { it.fetchedAt / MILLIS_PER_DAY }.size,
                ),
            )
        }
    }

    suspend fun rateOne(offer: FlightOffer): RatedOffer = rate(listOf(offer)).single()

    /** Prices of the offer's route and trip length in the median window, read before [before]. */
    suspend fun routeHistory(offer: FlightOffer, before: Instant, withBaggage: Boolean): List<Double> {
        val baggage = settings.current().baggage
        return routePrices(offer)
            .filter { Instant.ofEpochMilli(it.fetchedAt) < before }
            .map { it.pricePln + if (withBaggage) baggage.estimate(it.airline, it.returnDate != null) else 0.0 }
    }

    private suspend fun routePrices(offer: FlightOffer): List<HistoryPrice> {
        val since = (clock.instant() - PriceStats.MEDIAN_WINDOW).toEpochMilli()
        return dao.routePrices(offer.origin, offer.destination, offer.tripDays, since, offer.isTestData)
    }

    /** What this phone itself has read about a route. */
    suspend fun routePrices(origin: String, destination: String): RoutePrices {
        val test = settings.current().testData
        val today = LocalDate.now(clock)
        val days = dao.routeDays(origin, destination, test)
            .map { DayPrice(LocalDate.ofEpochDay(it.day), it.pricePln) }
        val since = (clock.instant() - CURRENT).toEpochMilli()
        val trips = dao.routeTrips(origin, destination, test, since, today.toString())
        return RoutePrices(days, usualPrice(days, today), trips.map(PriceHistoryEntity::toModel))
    }

    /** Prices for [query] read not long ago, for when nobody can be asked now. */
    suspend fun remembered(query: SearchQuery): List<FlightOffer> {
        val today = LocalDate.now(clock)
        return dao.queryPrices(
            origins = query.origins,
            anywhere = query.anywhere,
            destinations = query.destinations,
            test = settings.current().testData,
            since = (clock.instant() - CURRENT).toEpochMilli(),
            today = today.toString(),
        ).map(PriceHistoryEntity::toModel).filter { query.matches(it, today) }
    }

    suspend fun latest(offerKey: String): FlightOffer? = dao.latest(offerKey)?.toModel()

    fun observeOffer(offerKey: String): Flow<List<FlightOffer>> =
        dao.observeOffer(offerKey).map { rows -> rows.map(PriceHistoryEntity::toModel) }.flowOn(Dispatchers.Default)

    /** The lowest price in each hour in which the rule's routes were checked, and the cheapest flight now. */
    fun observeRule(rule: WatchRule): Flow<RuleHistory> = settings.settings.flatMapLatestDistinct { settings ->
        val baggage = settings.baggage
        val extra: (String, Boolean) -> Double =
            { airline, roundTrip -> if (rule.includeBaggageInAlert) baggage.estimate(airline, roundTrip) else 0.0 }
        combine(observeLows(rule, settings.testData), observeCheapest(rule, settings.testData)) { lows, cheapest ->
            RuleHistory(
                points = lows.groupBy { it.hour }.map { (hour, seen) ->
                    val low = seen.minOf { it.pricePln + extra(it.airline, it.roundTrip) }
                    PricePoint(Instant.ofEpochSecond(hour * SECONDS_PER_HOUR), low)
                },
                cheapest = cheapest.minByOrNull {
                    it.price + if (rule.includeBaggageInAlert) baggage.estimate(it) ?: 0.0 else 0.0
                },
            )
        }
    }.flowOn(Dispatchers.Default)

    /** A limit for [rule] that its own places, dates and conditions can reach; null without prices to rest on. */
    fun observeSuggestion(rule: WatchRule): Flow<RuleSuggestion?> = observeRule(rule).map { history ->
        val baggage = settings.current().baggage
        val now = history.cheapest?.let { offer ->
            if (rule.includeBaggageInAlert) baggage.estimate(offer)?.let { offer.price + it } else offer.price
        }
        // Without a known fee for baggage the price on the rule's terms is not known, and the rule stays silent.
        val feeUnknown = history.cheapest != null && now == null
        val limit = if (feeUnknown) null else LimitSuggestion.from(history.points, now, clock.zone)
        if (limit == null && !feeUnknown) null else RuleSuggestion(limit, history.cheapest)
    }

    private fun observeLows(rule: WatchRule, test: Boolean): Flow<List<HourlyLow>> {
        val query = rule.toQuery()
        return dao.observeRuleLows(
            origins = query.origins,
            anywhere = query.anywhere,
            destinations = query.destinations,
            minDays = query.tripLength.first,
            maxDays = query.tripLength.last,
            directOnly = query.directOnly,
            anyAirline = query.airlines.isEmpty(),
            airlines = query.airlines.toList(),
            departDate = query.exactDepart?.toString(),
            anyDepartDay = query.departWeekdays.isEmpty(),
            departDays = query.departWeekdays.toSqlite(),
            anyReturnDay = query.returnWeekdays.isEmpty(),
            returnDays = query.returnWeekdays.toSqlite(),
            openJaw = query.openJaw,
            separateTickets = query.separateTickets,
            departFrom = query.departHours.from,
            departLast = query.departHours.to - 1,
            returnFrom = query.returnHours.from,
            returnLast = query.returnHours.to - 1,
            test = test,
            since = (clock.instant() - PriceStats.MEDIAN_WINDOW).toEpochMilli(),
        )
    }

    private fun observeCheapest(rule: WatchRule, test: Boolean): Flow<List<FlightOffer>> {
        val query = rule.toQuery()
        return dao.observeRuleCheapest(
            origins = query.origins,
            anywhere = query.anywhere,
            destinations = query.destinations,
            minDays = query.tripLength.first,
            maxDays = query.tripLength.last,
            directOnly = query.directOnly,
            anyAirline = query.airlines.isEmpty(),
            airlines = query.airlines.toList(),
            departDate = query.exactDepart?.toString(),
            anyDepartDay = query.departWeekdays.isEmpty(),
            departDays = query.departWeekdays.toSqlite(),
            anyReturnDay = query.returnWeekdays.isEmpty(),
            returnDays = query.returnWeekdays.toSqlite(),
            openJaw = query.openJaw,
            separateTickets = query.separateTickets,
            departFrom = query.departHours.from,
            departLast = query.departHours.to - 1,
            returnFrom = query.returnHours.from,
            returnLast = query.returnHours.to - 1,
            test = test,
            since = (clock.instant() - CURRENT).toEpochMilli(),
            today = LocalDate.now(clock).toString(),
        ).map { rows -> rows.map(PriceHistoryEntity::toModel) }
    }

    private fun Set<DayOfWeek>.toSqlite(): List<String> = map { (it.value % DayOfWeek.entries.size).toString() }

    suspend fun forgetOld() = dao.deleteOlderThan((clock.instant() - KEEP).toEpochMilli())

    private companion object {
        const val SECONDS_PER_HOUR = 3_600L
        const val MILLIS_PER_DAY = 86_400_000L

        /** An older reading says nothing about what a flight costs now. */
        val CURRENT: Duration = Duration.ofDays(7)
        val KEEP: Duration = Duration.ofDays(180)
    }
}

data class RuleHistory(val points: List<PricePoint>, val cheapest: FlightOffer?)

/** [cheapest] is the flight behind the lowest price now; [price] is null when the fee for its baggage is not known. */
data class RuleSuggestion(val price: LimitSuggestion?, val cheapest: FlightOffer?)
