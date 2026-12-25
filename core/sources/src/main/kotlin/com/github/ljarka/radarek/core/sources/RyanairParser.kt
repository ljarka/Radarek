package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.FlightOffer
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the answer of Ryanair's `roundTripFares`. Throws [IllegalArgumentException] when the shape is unknown. */
internal object RyanairParser {
    private val json = Json { ignoreUnknownKeys = true }

    /** A return trip and its way there alone, from which trips with another way back are built. */
    class Fare(val trip: FlightOffer, val wayThere: FlightOffer)

    fun parse(body: String, sourceId: String, fetchedAt: Instant, passengers: Int): List<Fare> =
        json.decodeFromString<Response>(body).fares.map { fare ->
            val inbound = requireNotNull(fare.inbound) { "A return fare without the way back" }
            require(fare.outbound.price.currencyCode == inbound.price.currencyCode) {
                "Different currencies in one fare"
            }
            val wayThere = fare.outbound.toOffer(sourceId, fetchedAt)
            val back = LocalDateTime.parse(inbound.departureDate)
            val trip = wayThere.copy(
                returnDate = back.toLocalDate(),
                returnTime = back.toLocalTime(),
                price = fare.outbound.price.value + inbound.price.value,
            )
            Fare(trip.withLink(passengers), wayThere.withLink(passengers))
        }

    /** The answer of `oneWayFares`: the same shape without the way back. */
    fun parseOneWay(body: String, sourceId: String, fetchedAt: Instant, passengers: Int): List<FlightOffer> =
        json.decodeFromString<Response>(body).fares.map {
            it.outbound.toOffer(sourceId, fetchedAt).withLink(passengers)
        }

    private fun Leg.toOffer(sourceId: String, fetchedAt: Instant): FlightOffer {
        val departure = LocalDateTime.parse(departureDate)
        return FlightOffer(
            sourceId = sourceId,
            airline = RyanairAdapter.AIRLINE,
            origin = departureAirport.iataCode,
            destination = arrivalAirport.iataCode,
            departDate = departure.toLocalDate(),
            departTime = departure.toLocalTime(),
            price = price.value,
            currency = price.currencyCode,
            bookingUrl = "",
            fetchedAt = fetchedAt,
        )
    }

    private fun FlightOffer.withLink(passengers: Int) = copy(bookingUrl = BookingLinks.ryanair(toTrip(passengers)))

    @Serializable
    private data class Response(val fares: List<RawFare>)

    @Serializable
    private data class RawFare(val outbound: Leg, val inbound: Leg? = null)

    @Serializable
    private data class Leg(
        val departureAirport: Airport,
        val arrivalAirport: Airport,
        val departureDate: String,
        val price: Price,
    )

    @Serializable
    private data class Airport(val iataCode: String)

    @Serializable
    private data class Price(val value: Double, val currencyCode: String)
}
