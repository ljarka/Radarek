package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.domain.matches
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceIds
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.toKotlinDuration
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class ScanProgress(val done: Int, val total: Int, val label: String)

/**
 * Checks every active rule and every monitored bookmark once: by itself, or by asking the server.
 * One scan at a time, because two would download and announce the same things twice.
 */
@Singleton
class ScanEngine @Inject constructor(
    private val settings: SettingsRepository,
    private val onDevice: OnDeviceSearchRepository,
    private val client: RemoteScraperClient,
    private val watches: WatchRepository,
    private val saved: SavedOfferRepository,
    private val prices: PriceRepository,
    private val runs: SourceRunRepository,
    private val alerts: AlertEngine,
    private val clock: Clock,
) {
    private val oneAtATime = Mutex()

    /**
     * With [checkNow] the server searches right away; otherwise it only hands over what it has found by itself.
     * True when the server still searches for some rule or could not be reached, so that it is worth coming back soon.
     */
    suspend fun scan(checkNow: Boolean = false, onProgress: suspend (ScanProgress) -> Unit = {}): Boolean =
        oneAtATime.withLock {
            val current = settings.current()
            val today = LocalDate.now(clock)
            // Android may stop a long scan, so the rules that have waited longest go first.
            val rules = watches.all().filter { it.enabled && !it.isOver(today) }
                .sortedBy { it.lastCheckedAt ?: Instant.EPOCH }
            val bookmarks = saved.monitored()
                .filter { it.offer.departDate > today && it.offer.isTestData == current.testData }
            val reached = if (current.usesServer) {
                scanThroughServer(current, rules, bookmarks, checkNow, onProgress)
            } else {
                scanOnDevice(rules, bookmarks, onProgress)
                true
            }
            prices.forgetOld()
            !reached || watches.all().any { it.enabled && it.lastStatus == RunStatus.STILL_SEARCHING }
        }

    private suspend fun scanOnDevice(
        rules: List<WatchRule>,
        bookmarks: List<SavedOffer>,
        onProgress: suspend (ScanProgress) -> Unit,
    ) {
        val startedAt = clock.instant()
        val asked = mutableSetOf<String>()
        val total = rules.size + bookmarks.size
        // Bookmarks first: each is a single request, while a wide rule may take minutes.
        bookmarks.forEachIndexed { index, bookmark ->
            onProgress(ScanProgress(index, total, "${bookmark.offer.origin} → ${bookmark.offer.destination}"))
            val outcome = onDevice.search(bookmark.offer.toQuery())
            asked += outcome.runs.map { it.sourceId }
            outcome.offers.cheapestOf(bookmark)?.let { alerts.onSavedChecked(bookmark, it) }
        }
        for ((index, rule) in rules.withIndex()) {
            if (clock.instant() > startedAt + TIME_LIMIT) break
            onProgress(ScanProgress(bookmarks.size + index, total, rule.name))
            val outcome = onDevice.search(rule.toQuery())
            asked += outcome.runs.map { it.sourceId }
            watches.setChecked(rule.id, clock.instant(), outcome.runs.worstStatus())
            alerts.onRuleChecked(rule, outcome.offers, startedAt)
        }
        alerts.onSourcesChecked(asked)
        onProgress(ScanProgress(total, total, ""))
    }

    /**
     * Tells the server what to look for, downloads what it has found since last time and evaluates it here.
     * False when the server did not answer at all.
     */
    private suspend fun scanThroughServer(
        current: AppSettings,
        rules: List<WatchRule>,
        bookmarks: List<SavedOffer>,
        checkNow: Boolean,
        onProgress: suspend (ScanProgress) -> Unit,
    ): Boolean {
        val total = if (checkNow) rules.size + 1 else 1
        val found = mutableListOf<FlightOffer>()
        val serverRuns = mutableListOf<SourceRun>()
        val unfinished = mutableSetOf<Long>()
        onProgress(ScanProgress(0, total, SelfHostedSearchRepository.SERVER.name))
        val connection = try {
            client.putQueries(
                current.serverAccess,
                rules.map { it.toQuery() } + bookmarks.map { it.offer.toQuery() },
                current.homeAirports,
            )
            if (checkNow) unfinished += searchNow(current, rules, found, onProgress)
            onProgress(ScanProgress(total - 1, total, SelfHostedSearchRepository.SERVER.name))
            download(current, found, serverRuns)
            SourceRun(SelfHostedSearchRepository.SERVER.id, RunStatus.OK, found.size, ranAt = clock.instant())
        } catch (e: RemoteScraperException) {
            e.toRun(clock)
        }
        runs.record(listOf(connection))
        evaluate(found, rules, bookmarks, connection) { rule ->
            when {
                rule.id in unfinished -> RunStatus.STILL_SEARCHING
                serverRuns.isNotEmpty() -> serverRuns.worstStatus()
                else -> rule.lastStatus?.takeIf { it != RunStatus.NETWORK_ERROR } ?: RunStatus.OK
            }
        }
        // After the rules, so that a trip announced by a rule is not announced twice.
        if (current.exceptionalDeals && !connection.status.isFailure) checkDeals(current)
        alerts.onSourcesChecked(serverRuns.map { it.sourceId }.toSet() + connection.sourceId)
        onProgress(ScanProgress(total, total, ""))
        return connection.status != RunStatus.NETWORK_ERROR
    }

    private suspend fun checkDeals(current: AppSettings) {
        val today = LocalDate.now(clock)
        val report = try {
            client.deals(current.serverAccess)
        } catch (_: RemoteScraperException) {
            // An older server does not look for deals, and a broken connection is reported by the rest of the scan.
            return
        }
        alerts.onDealsFound(report.deals.filter { it.offer.isRealInPln() && it.offer.departDate > today })
    }

    /** Returns the rules that the server had no time to finish; it goes on with them by itself. */
    private suspend fun searchNow(
        current: AppSettings,
        rules: List<WatchRule>,
        found: MutableList<FlightOffer>,
        onProgress: suspend (ScanProgress) -> Unit,
    ): Set<Long> {
        val until = clock.instant() + TIME_LIMIT
        val unfinished = mutableSetOf<Long>()
        for ((index, rule) in rules.withIndex()) {
            val left = Duration.between(clock.instant(), until)
            if (left <= Duration.ZERO) {
                unfinished += rule.id
                continue
            }
            onProgress(ScanProgress(index, rules.size + 1, rule.name))
            val answer = client.search(current.serverAccess, rule.toQuery(), left.toKotlinDuration())
            if (answer == null) unfinished += rule.id
            val offers = answer?.offers.orEmpty().filter { it.isRealInPln() }
            prices.record(offers)
            found += offers
        }
        return unfinished
    }

    private suspend fun download(
        current: AppSettings,
        found: MutableList<FlightOffer>,
        newRuns: MutableList<SourceRun>,
    ) {
        var cursor = current.serverCursor
        do {
            val changes = client.changes(current.serverAccess, cursor)
            val offers = changes.offers.filter { it.isRealInPln() }
            prices.record(offers)
            runs.record(changes.runs)
            found += offers
            newRuns += changes.runs
            cursor = changes.next
            settings.update { it.copy(serverCursor = changes.next) }
        } while (changes.hasMore)
    }

    private suspend fun evaluate(
        found: List<FlightOffer>,
        rules: List<WatchRule>,
        bookmarks: List<SavedOffer>,
        connection: SourceRun,
        status: (WatchRule) -> RunStatus,
    ) {
        val today = LocalDate.now(clock)
        // A first download reaches back for weeks, and an old price is not a deal any more.
        val latest = found.filter { it.fetchedAt > clock.instant() - STILL_VALID }
            .sortedByDescending { it.fetchedAt }
            .distinctBy { it.offerKey }
        for (rule in rules) {
            val query = rule.toQuery()
            if (connection.status.isFailure) {
                watches.setNotChecked(rule.id, connection.status)
            } else {
                watches.setChecked(rule.id, clock.instant(), status(rule))
            }
            alerts.onRuleChecked(rule, latest.filter { query.matches(it, today) }, Instant.MAX)
        }
        for (bookmark in bookmarks) latest.cheapestOf(bookmark)?.let { alerts.onSavedChecked(bookmark, it) }
    }

    private fun FlightOffer.isRealInPln() = sourceId != SourceIds.FAKE && currency == FlightOffer.PLN

    private fun List<FlightOffer>.cheapestOf(bookmark: SavedOffer): FlightOffer? =
        filter { it.offerKey == bookmark.offer.offerKey }.minByOrNull { it.price }

    private fun FlightOffer.toQuery() = SearchQuery(
        origins = listOfNotNull(origin, returnTo),
        destinations = listOfNotNull(destination, returnFrom),
        openJaw = isOpenJaw,
        separateTickets = isSeparateTickets,
        exactDepart = departDate,
        exactReturn = returnDate,
        minTripDays = tripDays,
        maxTripDays = tripDays,
        directOnly = isDirect,
        airlines = airlines.toSet(),
    )

    private companion object {
        /** Android stops a worker after ten minutes. */
        val TIME_LIMIT: Duration = Duration.ofMinutes(7)
        val STILL_VALID: Duration = Duration.ofHours(24)
    }
}

/** What to show for a rule checked by several sources: a price from any of them is a success. */
internal fun List<SourceRun>.worstStatus(): RunStatus = when {
    any { it.status == RunStatus.OK } -> RunStatus.OK
    else -> map { it.status }.firstOrNull { it.isFailure } ?: RunStatus.EMPTY
}
