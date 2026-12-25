package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.domain.matches
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceResult
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.model.TripRequest
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeParseException
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Ryanair's public fare finder (`farfnd/v4/roundTripFares`): the cheapest return trip per destination
 * in a date window. EXPERIMENTAL: the request follows addresses published by people who use it, and
 * the parser was not yet checked against a live answer (docs/SOURCES.md says how to do that).
 */
class RyanairAdapter(
    private val http: PoliteHttpClient,
    private val clock: Clock,
    private val baseUrl: HttpUrl = "https://www.ryanair.com/".toHttpUrl(),
) : FlightSourceAdapter {
    override val info = SourceInfo(
        id = ID,
        name = "Ryanair",
        trust = SourceTrust.EXPERIMENTAL,
        airlines = setOf(AIRLINE),
        supportsAnywhere = true,
    )

    override fun bookingUrl(trip: TripRequest): String = BookingLinks.ryanair(trip)

    override suspend fun search(query: SearchQuery): SourceResult {
        val startedAt = clock.instant()
        val today = LocalDate.now(clock)
        val offers = mutableListOf<FlightOffer>()
        var problem: HttpResult? = null
        for (url in requestUrls(query, today)) {
            val answer = http.get(url)
            val body = answer.body
            if (body == null) {
                problem = answer
                // Refused: asking again would only make it worse.
                if (answer.status != RunStatus.NETWORK_ERROR) break else continue
            }
            try {
                offers += RyanairParser.parse(body, ID, clock.instant(), query.passengers)
            } catch (e: IllegalArgumentException) {
                problem = answer.copy(status = RunStatus.PARSE_ERROR, error = e.message)
                break
            } catch (e: DateTimeParseException) {
                problem = answer.copy(status = RunStatus.PARSE_ERROR, error = e.message)
                break
            }
        }
        val foreign = offers.firstOrNull { it.currency != FlightOffer.PLN }
        if (foreign != null) {
            problem = HttpResult(RunStatus.PARSE_ERROR, error = "Cena w ${foreign.currency} zamiast w PLN")
        }
        val matching = offers
            .filter { it.currency == FlightOffer.PLN && query.matches(it, today) }
            .distinctBy { it.offerKey to it.price }
        val run = SourceRun(
            sourceId = ID,
            status = problem?.status ?: if (matching.isEmpty()) RunStatus.EMPTY else RunStatus.OK,
            offersFound = matching.size,
            httpCode = problem?.httpCode,
            errorMessage = problem?.error?.take(MAX_ERROR_LENGTH),
            ranAt = startedAt,
            durationMs = Duration.between(startedAt, clock.instant()).toMillis(),
        )
        return SourceResult(matching, run)
    }

    /**
     * One request per origin and month, because each answer has only the cheapest trip per
     * destination. A few destinations are asked for by name, more of them (or "anywhere") at once.
     */
    internal fun requestUrls(query: SearchQuery, today: LocalDate): List<HttpUrl> {
        if (query.airlines.isNotEmpty() && AIRLINE !in query.airlines) return emptyList()
        val range = query.departRange(today)
        val months = generateSequence(range.from) { it.plusMonths(1).withDayOfMonth(1) }
            .takeWhile { it <= range.to }
            .map { it to minOf(range.to, it.withDayOfMonth(it.lengthOfMonth())) }
            .toList()
        val destinations: List<String?> =
            if (query.destinations.size in 1..MAX_NAMED_DESTINATIONS) query.destinations else listOf(null)
        return query.origins.flatMap { origin ->
            destinations.flatMap { destination ->
                months.map { (from, to) -> requestUrl(query, origin, destination, from, to) }
            }
        }
    }

    private fun requestUrl(
        query: SearchQuery,
        origin: String,
        destination: String?,
        from: LocalDate,
        to: LocalDate,
    ): HttpUrl {
        val stay = query.tripLength
        return baseUrl.newBuilder().addPathSegments("api/farfnd/v4/roundTripFares")
            .addQueryParameter("departureAirportIataCode", origin)
            .apply { if (destination != null) addQueryParameter("arrivalAirportIataCode", destination) }
            .addQueryParameter("outboundDepartureDateFrom", from.toString())
            .addQueryParameter("outboundDepartureDateTo", to.toString())
            .addQueryParameter("inboundDepartureDateFrom", from.plusDays(stay.first.toLong()).toString())
            .addQueryParameter("inboundDepartureDateTo", to.plusDays(stay.last.toLong()).toString())
            .addQueryParameter("durationFrom", stay.first.toString())
            .addQueryParameter("durationTo", stay.last.toString())
            .addWeekdays("outboundDepartureDaysOfWeek", query.departWeekdays)
            .addWeekdays("inboundDepartureDaysOfWeek", query.returnWeekdays)
            .addQueryParameter("outboundDepartureTimeFrom", "00:00")
            .addQueryParameter("outboundDepartureTimeTo", "23:59")
            .addQueryParameter("inboundDepartureTimeFrom", "00:00")
            .addQueryParameter("inboundDepartureTimeTo", "23:59")
            .addQueryParameter("adultPaxCount", query.passengers.toString())
            .addQueryParameter("market", "pl-pl")
            .addQueryParameter("currency", FlightOffer.PLN)
            .addQueryParameter("searchMode", "ALL")
            .build()
    }

    private fun HttpUrl.Builder.addWeekdays(name: String, days: Set<DayOfWeek>) = apply {
        if (days.isNotEmpty()) addQueryParameter(name, days.sorted().joinToString(","))
    }

    companion object {
        const val ID = "ryanair"
        const val AIRLINE = "FR"
        private const val MAX_NAMED_DESTINATIONS = 3
        private const val MAX_ERROR_LENGTH = 300
    }
}
