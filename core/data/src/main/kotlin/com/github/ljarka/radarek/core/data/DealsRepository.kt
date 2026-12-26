package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

sealed interface DealsAnswer {
    /** Deals are found only by the server. */
    data object NoServer : DealsAnswer

    /** The server is from before version 0.4 and does not look for deals. */
    data object OldServer : DealsAnswer

    /** [last] is what the server found before, when the phone still has it. */
    data class Failed(val broken: BrokenConnection, val last: DealsReport? = null) : DealsAnswer

    data class Found(val report: DealsReport) : DealsAnswer
}

/** With [broken] the prices are only those that this phone has read. */
data class RouteAnswer(val prices: RoutePrices, val broken: BrokenConnection? = null)

/** Deals found by the server and the price history of whole routes. */
@Singleton
class DealsRepository @Inject constructor(
    private val client: RemoteScraperClient,
    private val settings: SettingsRepository,
    private val prices: PriceRepository,
    private val memory: DealsMemory,
    private val doctor: ConnectionDoctor,
) {
    /** Changes when the server is connected, disconnected or replaced. */
    val server: Flow<Any?> = settings.settings.map {
        if (it.usesServer) it.serverAccess else null
    }.distinctUntilChanged()

    suspend fun deals(): DealsAnswer {
        val current = settings.current()
        if (!current.usesServer) return DealsAnswer.NoServer
        return try {
            val report = client.deals(current.serverAccess)
            if (report.checkedAt != null) memory.keep(current.serverUrl, report)
            DealsAnswer.Found(report)
        } catch (e: RemoteScraperException) {
            when (e.httpCode) {
                RemoteScraperClient.NOT_FOUND -> DealsAnswer.OldServer
                else -> DealsAnswer.Failed(doctor.diagnose(e), memory.last(current.serverUrl))
            }
        }
    }

    /** The server's history when it has one, because it asks the same question every day; else what this phone has read. */
    suspend fun route(origin: String, destination: String): RouteAnswer {
        val own = prices.routePrices(origin, destination)
        val current = settings.current()
        val server = try {
            if (current.usesServer) client.route(current.serverAccess, origin, destination) else null
        } catch (e: RemoteScraperException) {
            // An older server has no history of routes, which is not a broken connection.
            return RouteAnswer(own, doctor.diagnose(e).takeIf { e.httpCode != RemoteScraperClient.NOT_FOUND })
        }
        if (server == null || server.days.isEmpty()) return RouteAnswer(own)
        val trips = (server.trips.filter { it.sourceId != SourceIds.FAKE } + own.trips)
            .sortedByDescending { it.fetchedAt }.distinctBy(FlightOffer::offerKey).sortedBy(FlightOffer::price)
        return RouteAnswer(server.copy(days = server.days.sortedBy(DayPrice::date), trips = trips))
    }

    /** Puts a trip seen only on the server into the price history, so that its details can be opened. */
    suspend fun remember(offer: FlightOffer) = prices.record(listOf(offer))
}
