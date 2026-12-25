package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceResult
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.model.TripRequest

/**
 * An airline the phone does not read by itself: it opens the airline's page and the user types the
 * price in. The self-hosted server may still scan it (`server/`).
 */
class DeepLinkAdapter(id: String, name: String, airlines: Set<String>, private val link: (TripRequest) -> String) :
    FlightSourceAdapter {
    override val info = SourceInfo(id, name, SourceTrust.DEEP_LINK_ONLY, airlines)

    override suspend fun search(query: SearchQuery): SourceResult =
        error("${info.name} is opened by the user, not searched")

    override fun bookingUrl(trip: TripRequest): String = link(trip)

    companion object {
        fun all(): List<DeepLinkAdapter> = listOf(
            DeepLinkAdapter("wizzair", "Wizz Air", setOf("W6", "W4", "W9"), BookingLinks::wizzAir),
            DeepLinkAdapter("lot", "LOT", setOf("LO")) { BookingLinks.lot() },
            DeepLinkAdapter("google", "Google Flights", emptySet(), BookingLinks::googleFlights),
        )
    }
}
