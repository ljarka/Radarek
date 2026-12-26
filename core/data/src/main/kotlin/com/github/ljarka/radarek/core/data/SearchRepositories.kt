package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.domain.SourceHealth
import com.github.ljarka.radarek.core.domain.matches
import com.github.ljarka.radarek.core.model.FlightSearchRepository
import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchOutcome
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.sources.FakeFlightSourceAdapter
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** All sources built into the app, and which of them may be searched now. */
@Singleton
class SourceRegistry @Inject constructor(private val adapters: List<@JvmSuppressWildcards FlightSourceAdapter>) {
    val fake: FakeFlightSourceAdapter = adapters.filterIsInstance<FakeFlightSourceAdapter>().single()

    /** Everything except test data, for the settings screen and the links to airlines. */
    val real: List<FlightSourceAdapter> = adapters.filter { it.info.trust != SourceTrust.TEST_DATA }

    /** Test data replaces the real sources instead of joining them. */
    fun searchable(settings: AppSettings): List<FlightSourceAdapter> = if (settings.testData) {
        listOf(fake)
    } else {
        real.filter { it.info.trust != SourceTrust.DEEP_LINK_ONLY && it.info.id !in settings.disabledSources }
    }
}

/** The phone asks the airlines itself. */
class OnDeviceSearchRepository @Inject constructor(
    private val registry: SourceRegistry,
    private val settings: SettingsRepository,
    private val prices: PriceRepository,
    private val runs: SourceRunRepository,
    private val clock: Clock,
) : FlightSearchRepository {
    override fun sources(): Flow<List<SourceInfo>> = settings.settings.map { current ->
        if (current.testData) listOf(registry.fake.info) else registry.real.map { it.info }
    }

    override suspend fun search(query: SearchQuery): SearchOutcome {
        val results = registry.searchable(settings.current())
            .filter {
                query.airlines.isEmpty() || it.info.airlines.isEmpty() ||
                    it.info.airlines.any(query.airlines::contains)
            }
            .map { adapter ->
                val history = runs.recent(adapter.info.id)
                val blockedUntil = SourceHealth.blockedUntil(history, clock.instant())
                if (blockedUntil != null) {
                    // Not recorded: the source was not asked.
                    val time = blockedUntil.atZone(ZoneId.systemDefault()).format(HOUR)
                    SearchOutcome(
                        emptyList(),
                        listOf(history.first().copy(offersFound = 0, errorMessage = "Przerwa do $time")),
                    )
                } else {
                    val result = adapter.search(query)
                    if (adapter is FakeFlightSourceAdapter) {
                        addTestHistory(
                            adapter,
                            result.offers.map {
                                it.offerKey
                            }.toSet(),
                            result.offers,
                        )
                    }
                    prices.record(result.offers)
                    runs.record(listOf(result.run))
                    SearchOutcome(result.offers, listOf(result.run))
                }
            }
        return SearchOutcome(results.flatMap { it.offers }, results.flatMap { it.runs })
    }

    private suspend fun addTestHistory(
        adapter: FakeFlightSourceAdapter,
        keys: Set<String>,
        offers: List<com.github.ljarka.radarek.core.model.FlightOffer>,
    ) {
        val fresh = keys.filter { prices.latest(it) == null }.toSet()
        prices.record(offers.filter { it.offerKey in fresh }.flatMap(adapter::pastPrices))
    }

    private companion object {
        val HOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
    }
}

/** The user's own server asks the airlines and the phone only talks to it. */
class SelfHostedSearchRepository @Inject constructor(
    private val client: RemoteScraperClient,
    private val settings: SettingsRepository,
    private val prices: PriceRepository,
    private val runs: SourceRunRepository,
    private val clock: Clock,
) : FlightSearchRepository {
    override fun sources(): Flow<List<SourceInfo>> = settings.settings.map { listOf(SERVER) }

    override suspend fun search(query: SearchQuery): SearchOutcome {
        val today = LocalDate.now(clock)
        return try {
            val found = client.search(settings.current().serverAccess, query) ?: return SearchOutcome(
                emptyList(),
                listOf(SourceRun(SERVER.id, RunStatus.STILL_SEARCHING, ranAt = clock.instant())),
            )
            val offers = found.offers.filter { it.sourceId != SourceIds.FAKE && query.matches(it, today) }
            // The next download brings the same readings; the price history keeps each of them once.
            prices.record(offers)
            runs.record(listOf(SourceRun(SERVER.id, RunStatus.OK, offers.size, ranAt = clock.instant())))
            SearchOutcome(offers, found.runs)
        } catch (e: RemoteScraperException) {
            val run = e.toRun(clock)
            runs.record(listOf(run))
            SearchOutcome(emptyList(), listOf(run))
        }
    }

    companion object {
        val SERVER = SourceInfo("server", "Twój serwer", SourceTrust.EXPERIMENTAL, supportsAnywhere = true)
    }
}

internal fun RemoteScraperException.toRun(clock: Clock) = SourceRun(
    sourceId = SelfHostedSearchRepository.SERVER.id,
    status = status,
    httpCode = httpCode,
    errorMessage = message,
    ranAt = clock.instant(),
)

/** Picks the phone or the server by the current setting, so that screens need not know. Test data is always local. */
@Singleton
class SwitchingSearchRepository @Inject constructor(
    private val settings: SettingsRepository,
    private val onDevice: OnDeviceSearchRepository,
    private val selfHosted: SelfHostedSearchRepository,
) : FlightSearchRepository {
    override suspend fun search(query: SearchQuery): SearchOutcome = settings.current().repository().search(query)

    override fun sources(): Flow<List<SourceInfo>> = settings.settings.flatMapLatestDistinct {
        it.repository().sources()
    }

    private fun AppSettings.repository(): FlightSearchRepository = if (usesServer) selfHosted else onDevice
}

internal val AppSettings.usesServer: Boolean
    get() = serverOn && !testData
