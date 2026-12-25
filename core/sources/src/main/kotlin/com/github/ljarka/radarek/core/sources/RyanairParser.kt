package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.FlightOffer
import java.time.Instant
import java.time.LocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the answer of Ryanair's `roundTripFares`. Throws [IllegalArgumentException] when the shape is unknown. */
internal object RyanairParser {
    private val json = Json { ignoreUnknownKeys = true }

    fun parse(body: String, sourceId: String, fetchedAt: Instant, passengers: Int): List<FlightOffer> =
        json.decodeFromString<Response>(body).fares.map { fare ->
            val out = LocalDateTime.parse(fare.outbound.departureDate)
            val back = LocalDateTime.parse(fare.inbound.departureDate)
            val currency = fare.outbound.price.currencyCode
            require(currency == fare.inbound.price.currencyCode) { "Different currencies in one fare" }
            val offer = FlightOffer(
                sourceId = sourceId,
                airline = RyanairAdapter.AIRLINE,
                origin = fare.outbound.departureAirport.iataCode,
                destination = fare.outbound.arrivalAirport.iataCode,
                departDate = out.toLocalDate(),
                returnDate = back.toLocalDate(),
                departTime = out.toLocalTime(),
                returnTime = back.toLocalTime(),
                stops = 0,
                price = fare.outbound.price.value + fare.inbound.price.value,
                currency = currency,
                bookingUrl = "",
                fetchedAt = fetchedAt,
            )
            offer.copy(bookingUrl = BookingLinks.ryanair(offer.toTrip(passengers)))
        }

    @Serializable
    private data class Response(val fares: List<Fare>)

    @Serializable
    private data class Fare(val outbound: Leg, val inbound: Leg)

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
