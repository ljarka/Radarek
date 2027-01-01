package com.github.ljarka.radarek.core.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.ljarka.radarek.core.database.RadarekDatabase
import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.DealsReport
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.RoutePrices
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceResult
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAlert
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.TripRequest
import com.github.ljarka.radarek.core.model.WatchedStays
import com.github.ljarka.radarek.core.sources.FakeFlightSourceAdapter
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import com.github.ljarka.radarek.core.sources.ServerAccess
import com.github.ljarka.radarek.core.sources.ServerChanges
import com.github.ljarka.radarek.core.sources.ServerHealth
import com.github.ljarka.radarek.core.sources.ServerSearch
import com.github.ljarka.radarek.core.sources.StayClient
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.time.Duration
import kotlinx.coroutines.flow.MutableStateFlow

/** The whole data layer on an in-memory database, with an airline, a server and a clock that tests control. */
class Fixture {
    val clock = MovingClock(Instant.parse("2026-12-25T12:00:00Z"))
    val airline = StubAirline(clock)
    val server = StubServer()
    val sent = mutableListOf<AlertEntry>()

    val database = Room.inMemoryDatabaseBuilder(
        ApplicationProvider.getApplicationContext(),
        RadarekDatabase::class.java,
    )
        .build()
    private val store = MemoryStore()
    val settings = SettingsRepository(store)
    val connectivity = StubConnectivity()
    val registry = SourceRegistry(listOf(airline, FakeFlightSourceAdapter(clock)))
    val prices = PriceRepository(database.priceHistory(), settings, clock)
    val saved = SavedOfferRepository(database.savedOffers(), clock)
    val watches = WatchRepository(database.watchRules())
    val runs = SourceRunRepository(database.sourceRuns(), clock)
    val doctor = ConnectionDoctor(connectivity, server, settings, runs, clock)
    val alerts = AlertRepository(database.alertLog())
    val ideas = IdeaRepository(database.ideas(), server, settings, clock)
    val deals = DealsRepository(server, settings, prices, DealsMemory(store, clock), doctor)
    val staySource = StubStays()
    val stays = StayRepository(staySource, settings, store, doctor, clock)
    val stayWatches = StayWatches(store)
    val staysSent = mutableListOf<StayAlert>()
    private val stayNotifier = object : StayNotifier {
        override fun words(watch: StayWatch, stay: Stay) = watch.name to stay.name

        override fun notify(alert: StayAlert) {
            staysSent += alert
        }
    }
    val stayChecker = StayChecker(staySource, settings, stayWatches, stayNotifier, clock)
    val cleaner =
        TestDataCleaner(database.priceHistory(), database.savedOffers(), database.alertLog(), database.sourceRuns())
    val onDevice = OnDeviceSearchRepository(registry, settings, prices, runs, clock)
    val selfHosted = SelfHostedSearchRepository(server, settings, prices, runs, clock)
    private val notifier = object : AlertNotifier {
        override fun notify(alert: AlertEntry) {
            sent += alert
        }
    }
    private val engine = AlertEngine(prices, alerts, runs, settings, notifier, AlertTexts(registry), clock)
    val scan = ScanEngine(settings, onDevice, server, watches, saved, prices, runs, engine, clock)

    fun offer(price: Double, destination: String = "BCN") = FlightOffer(
        sourceId = airline.info.id,
        airline = "FR",
        origin = "POZ",
        destination = destination,
        departDate = LocalDate.parse("2027-01-14"),
        returnDate = LocalDate.parse("2027-01-17"),
        price = price,
        bookingUrl = "https://example.com",
        fetchedAt = clock.instant(),
    )
}

class MovingClock(var now: Instant) : Clock() {
    override fun instant(): Instant = now
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = this
}

class StubConnectivity : Connectivity {
    override val online = MutableStateFlow(true)
}

class StubAirline(private val clock: Clock) : FlightSourceAdapter {
    var offers: List<FlightOffer> = emptyList()
    var status = RunStatus.OK
    var asked = 0

    override val info = SourceInfo("ryanair", "Ryanair", SourceTrust.EXPERIMENTAL, setOf("FR"), supportsAnywhere = true)

    override fun bookingUrl(trip: TripRequest) = "https://example.com"

    override suspend fun search(query: SearchQuery): SourceResult {
        asked++
        val found = offers.map { it.copy(fetchedAt = clock.instant()) }
        return SourceResult(found, SourceRun(info.id, status, found.size, ranAt = clock.instant()))
    }
}

class StubStays : StayClient {
    /** What the server answers with instead of stays. */
    var refusal: Int? = null
    var down = false
    var found: StayDeals? = null
    var results: StayResults? = null
    var details: StayDetails? = null
    var known: WatchedStays? = null
    var watches: List<StayWatch> = emptyList()

    private fun <T> answer(value: T): T {
        if (down) throw RemoteScraperException(RunStatus.NETWORK_ERROR, null, "down")
        refusal?.let { throw RemoteScraperException(RunStatus.NETWORK_ERROR, it, "no") }
        return value
    }

    override suspend fun deals(access: ServerAccess) = checkNotNull(answer(found))

    override suspend fun search(access: ServerAccess, areas: List<String>, party: StayParty) = answer(results)

    override suspend fun place(access: ServerAccess, id: String, party: StayParty) = checkNotNull(answer(details))

    override suspend fun putWatches(access: ServerAccess, watches: List<StayWatch>) {
        this.watches = answer(watches)
    }

    override suspend fun watched(access: ServerAccess) = checkNotNull(answer(known))
}

class StubServer : RemoteScraperClient {
    var down = false
    var found: List<FlightOffer> = emptyList()
    val pages = ArrayDeque<ServerChanges>()
    var queries: List<SearchQuery> = emptyList()
    val cursors = mutableListOf<String?>()
    var answerIdeas: (List<Idea>) -> List<Idea> = { it }

    private fun check() {
        if (down) throw RemoteScraperException(RunStatus.NETWORK_ERROR, null, "down")
    }

    override suspend fun health(access: ServerAccess): ServerHealth {
        check()
        return ServerHealth("test", emptyList())
    }

    var home: List<String> = emptyList()
    var report: DealsReport? = null
    var route = RoutePrices()

    override suspend fun deals(access: ServerAccess): DealsReport {
        check()
        return report ?: throw RemoteScraperException(RunStatus.NETWORK_ERROR, RemoteScraperClient.NOT_FOUND, "old")
    }

    override suspend fun route(access: ServerAccess, origin: String, destination: String): RoutePrices {
        check()
        return route
    }

    override suspend fun putQueries(access: ServerAccess, queries: List<SearchQuery>, home: List<String>) {
        check()
        this.queries = queries
        this.home = home
    }

    var stillSearching = false

    override suspend fun search(access: ServerAccess, query: SearchQuery, patience: Duration): ServerSearch? =
        ServerSearch(found, emptyList()).also { check() }.takeUnless { stillSearching }

    override suspend fun syncIdeas(access: ServerAccess, ideas: List<Idea>): List<Idea> {
        check()
        return answerIdeas(ideas)
    }

    override suspend fun changes(access: ServerAccess, cursor: String?): ServerChanges {
        check()
        cursors += cursor
        return pages.removeFirstOrNull() ?: ServerChanges(emptyList(), emptyList(), cursor ?: "0")
    }
}

private class MemoryStore : DataStore<Preferences> {
    override val data = MutableStateFlow(emptyPreferences())

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
        transform(data.value).also { data.value = it }
}
