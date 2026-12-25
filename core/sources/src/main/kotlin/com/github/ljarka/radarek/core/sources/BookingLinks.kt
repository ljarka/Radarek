package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.TripRequest
import okhttp3.HttpUrl.Companion.toHttpUrl

fun FlightOffer.toTrip(passengers: Int = 1) = TripRequest(origin, destination, departDate, returnDate, passengers)

/** Search pages of airlines, pre-filled where the airline's address allows it. Opened by the user, never fetched. */
object BookingLinks {
    fun ryanair(trip: TripRequest): String =
        "https://www.ryanair.com/pl/pl/trip/flights/select".toHttpUrl().newBuilder()
            .addQueryParameter("adults", trip.passengers.toString())
            .addQueryParameter("teens", "0")
            .addQueryParameter("children", "0")
            .addQueryParameter("infants", "0")
            .addQueryParameter("dateOut", trip.departDate.toString())
            .addQueryParameter("dateIn", trip.returnDate?.toString().orEmpty())
            .addQueryParameter("isConnectedFlight", "false")
            .addQueryParameter("isReturn", (trip.returnDate != null).toString())
            .addQueryParameter("originIata", trip.origin)
            .addQueryParameter("destinationIata", trip.destination)
            .build().toString()

    fun wizzAir(trip: TripRequest): String = "https://wizzair.com/pl-pl/booking/select-flight".toHttpUrl().newBuilder()
        .addPathSegment(trip.origin)
        .addPathSegment(trip.destination)
        .addPathSegment(trip.departDate.toString())
        .addPathSegment(trip.returnDate?.toString() ?: "null")
        .addPathSegment(trip.passengers.toString())
        .addPathSegments("0/0/null")
        .build().toString()

    /** LOT publishes no address with a pre-filled route, so this is just its start page. */
    fun lot(): String = "https://www.lot.com/pl/pl"

    fun googleFlights(trip: TripRequest): String {
        val dates = "on ${trip.departDate}" + trip.returnDate?.let { " through $it" }.orEmpty()
        return "https://www.google.com/travel/flights".toHttpUrl().newBuilder()
            .addQueryParameter("q", "Flights from ${trip.origin} to ${trip.destination} $dates")
            .addQueryParameter("hl", "pl")
            .addQueryParameter("curr", FlightOffer.PLN)
            .build().toString()
    }
}
