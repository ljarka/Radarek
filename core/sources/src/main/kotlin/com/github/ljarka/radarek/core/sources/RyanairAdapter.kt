package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.domain.matches
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.model.HourRange
import com.github.ljarka.radarek.core.model.Nearby
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceResult
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.model.TripRequest
import com.github.ljarka.radarek.core.model.isFar
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/**
 * Ryanair's public fare finder (`farfnd/v4/roundTripFares`): the cheapest return trip per destination
 * in a date window, and `oneWayFares` for trips that come back another way. EXPERIMENTAL: the request follows addresses published by people who use it, and
 * the parser was not yet checked against a live answer (docs/SOURCES.md says how to do that).
 */
class RyanairAdapter(
    private val http: PoliteHttpClient,
    private val clock: Clock,
    private val rates: ExchangeRates,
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
        val session = Session()
        // It flies only around Europe, so questions about Japan would be a waste of minutes.
        val urls = if (query.isFar) emptyList() else requestUrls(query, today)
        val fares = urls.flatMap { url ->
            session.ask(url) { RyanairParser.parse(it, ID, clock.instant(), query.passengers) }
        }
        val offers = fares.mapNotNull { session.inPln(it.trip) }.toMutableList()
        if (query.openJaw) offers += openJawTrips(query, today, fares, session)
        val matching = offers
            .filter { query.matches(it, today) }
            .distinctBy { it.offerKey to it.price }
        val problem = session.problem
        val run = SourceRun(
            sourceId = ID,
            status = problem?.status ?: if (fares.isEmpty()) RunStatus.EMPTY else RunStatus.OK,
            offersFound = matching.size,
            httpCode = problem?.httpCode,
            errorMessage = problem?.error?.take(MAX_ERROR_LENGTH),
            ranAt = startedAt,
            durationMs = Duration.between(startedAt, clock.instant()).toMillis(),
        )
        return SourceResult(matching, run)
    }

    /** The requests of one search and what went wrong. After a refusal nothing more is asked. */
    private inner class Session {
        var problem: HttpResult? = null
            private set
        private var refused = false

        suspend fun <T> ask(url: HttpUrl, parse: (String) -> List<T>): List<T> {
            if (refused) return emptyList()
            val answer = http.get(url)
            val body = answer.body
            if (body == null) {
                problem = answer
                refused = answer.status != RunStatus.NETWORK_ERROR
                return emptyList()
            }
            return try {
                parse(body)
            } catch (e: IllegalArgumentException) {
                changed(answer, e)
            } catch (e: DateTimeParseException) {
                changed(answer, e)
            }
        }

        private fun <T> changed(answer: HttpResult, error: Exception): List<T> {
            problem = answer.copy(status = RunStatus.PARSE_ERROR, error = error.message)
            refused = true
            return emptyList()
        }

        suspend fun inPln(offer: FlightOffer): FlightOffer? = rates.toPln(offer).also {
            if (it == null) {
                problem = HttpResult(RunStatus.PARSE_ERROR, error = "Brak kursu waluty, w której linia podała ceny")
            }
        }
    }

    /**
     * Takes the cheapest ways there and looks for other ways back: from a neighbouring airport or to
     * another of the home airports. Only for a few trips, because each way back is a request of its own.
     */
    private suspend fun openJawTrips(
        query: SearchQuery,
        today: LocalDate,
        fares: List<RyanairParser.Fare>,
        session: Session,
    ): List<FlightOffer> {
        val waysThere = fares.filter { query.matches(it.trip, today) }
            .mapNotNull { session.inPln(it.wayThere) }
            .sortedBy { it.price }
            .distinctBy { it.destination }
            .take(MAX_OPEN_JAW_TRIPS)
        return waysThere.flatMap { there ->
            val exits = listOf(there.destination) + Nearby.of(there.destination).take(1)
            exits.filter { it != there.destination || query.origins.size > 1 }.flatMap { exit ->
                session.ask(wayBackUrl(query, there, exit)) {
                    RyanairParser.parseOneWay(it, ID, clock.instant(), query.passengers)
                }
                    .filter { it.destination in query.origins }
                    .filterNot { it.origin == there.destination && it.destination == there.origin }
                    .mapNotNull { session.inPln(it) }
                    .map { back -> there.with(back) }
            }
        }
    }

    private fun FlightOffer.with(back: FlightOffer) = copy(
        returnDate = back.departDate,
        returnTime = back.departTime,
        returnFrom = back.origin.takeIf { it != destination },
        returnTo = back.destination.takeIf { it != origin },
        returnBookingUrl = back.bookingUrl,
        price = price + back.price,
        originalPrice = null,
        originalCurrency = null,
    )

    internal fun wayBackUrl(query: SearchQuery, there: FlightOffer, exit: String): HttpUrl {
        val exact = query.exactReturn
        val from = exact ?: there.departDate.plusDays(query.tripLength.first.toLong())
        val to = exact ?: there.departDate.plusDays(query.tripLength.last.toLong())
        return baseUrl.newBuilder().addPathSegments("api/farfnd/v4/oneWayFares")
            .addQueryParameter("departureAirportIataCode", exit)
            .apply { query.origins.singleOrNull()?.let { addQueryParameter("arrivalAirportIataCode", it) } }
            .addQueryParameter("outboundDepartureDateFrom", from.toString())
            .addQueryParameter("outboundDepartureDateTo", to.toString())
            .addWeekdays("outboundDepartureDaysOfWeek", query.returnWeekdays)
            .addHours("outbound", query.returnHours)
            .addCommon(query)
            .build()
    }

    private fun HttpUrl.Builder.addHours(leg: String, hours: HourRange) = apply {
        addQueryParameter("${leg}DepartureTimeFrom", "%02d:00".format(Locale.ROOT, hours.from))
        addQueryParameter("${leg}DepartureTimeTo", "%02d:59".format(Locale.ROOT, hours.to - 1))
    }

    private fun HttpUrl.Builder.addCommon(query: SearchQuery) = apply {
        addQueryParameter("adultPaxCount", query.passengers.toString())
        addQueryParameter("market", "pl-pl")
        addQueryParameter("currency", FlightOffer.PLN)
        addQueryParameter("searchMode", "ALL")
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
            .addHours("outbound", query.departHours)
            .addHours("inbound", query.returnHours)
            .addCommon(query)
            .build()
    }

    private fun HttpUrl.Builder.addWeekdays(name: String, days: Set<DayOfWeek>) = apply {
        if (days.isNotEmpty()) addQueryParameter(name, days.sorted().joinToString(","))
    }

    companion object {
        const val ID = "ryanair"
        const val AIRLINE = "FR"
        private const val MAX_NAMED_DESTINATIONS = 3
        private const val MAX_OPEN_JAW_TRIPS = 5
        private const val MAX_ERROR_LENGTH = 300
    }
}
