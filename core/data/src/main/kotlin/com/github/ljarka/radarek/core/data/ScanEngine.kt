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
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

data class ScanProgress(val done: Int, val total: Int, val label: String)

/** Checks every active rule and every monitored bookmark once: by itself, or by asking the server. */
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
    suspend fun scan(onProgress: suspend (ScanProgress) -> Unit = {}) {
        val current = settings.current()
        val rules = watches.all().filter { it.enabled }
        val today = LocalDate.now(clock)
        val bookmarks = saved.monitored()
            .filter { it.offer.departDate > today && it.offer.isTestData == current.testData }
        if (current.usesServer) {
            scanThroughServer(current, rules, bookmarks, onProgress)
        } else {
            scanOnDevice(rules, bookmarks, onProgress)
        }
    }

    private suspend fun scanOnDevice(
        rules: List<WatchRule>,
        bookmarks: List<SavedOffer>,
        onProgress: suspend (ScanProgress) -> Unit,
    ) {
        val startedAt = clock.instant()
        val asked = mutableSetOf<String>()
        val total = rules.size + bookmarks.size
        rules.forEachIndexed { index, rule ->
            onProgress(ScanProgress(index, total, rule.name))
            val outcome = onDevice.search(rule.toQuery())
            asked += outcome.runs.map { it.sourceId }
            watches.setChecked(rule.id, clock.instant(), outcome.runs.worstStatus())
            alerts.onRuleChecked(rule, outcome.offers, startedAt)
        }
        bookmarks.forEachIndexed { index, bookmark ->
            onProgress(
                ScanProgress(rules.size + index, total, "${bookmark.offer.origin} → ${bookmark.offer.destination}"),
            )
            val outcome = onDevice.search(bookmark.offer.toQuery())
            asked += outcome.runs.map { it.sourceId }
            outcome.offers.cheapestOf(bookmark)?.let { alerts.onSavedChecked(bookmark, it) }
        }
        alerts.onSourcesChecked(asked)
        onProgress(ScanProgress(total, total, ""))
    }

    /** Tells the server what to look for, downloads what it has found since last time and evaluates it here. */
    private suspend fun scanThroughServer(
        current: AppSettings,
        rules: List<WatchRule>,
        bookmarks: List<SavedOffer>,
        onProgress: suspend (ScanProgress) -> Unit,
    ) {
        val today = LocalDate.now(clock)
        val found = mutableListOf<FlightOffer>()
        val serverRuns = mutableListOf<SourceRun>()
        onProgress(ScanProgress(0, 2, SelfHostedSearchRepository.SERVER.name))
        val connection = try {
            client.putQueries(current.serverAccess, rules.map { it.toQuery() } + bookmarks.map { it.offer.toQuery() })
            var cursor = current.serverCursor
            do {
                val changes = client.changes(current.serverAccess, cursor)
                val offers = changes.offers.filter { it.sourceId != SourceIds.FAKE && it.currency == FlightOffer.PLN }
                prices.record(offers)
                runs.record(changes.runs)
                found += offers
                serverRuns += changes.runs
                cursor = changes.next
                settings.update { it.copy(serverCursor = changes.next) }
            } while (changes.hasMore)
            SourceRun(SelfHostedSearchRepository.SERVER.id, RunStatus.OK, found.size, ranAt = clock.instant())
        } catch (e: RemoteScraperException) {
            e.toRun(clock)
        }
        runs.record(listOf(connection))
        onProgress(ScanProgress(1, 2, SelfHostedSearchRepository.SERVER.name))
        val latest = found.sortedByDescending { it.fetchedAt }.distinctBy { it.offerKey }
        for (rule in rules) {
            val query = rule.toQuery()
            watches.setChecked(
                rule.id,
                clock.instant(),
                if (connection.status.isFailure) connection.status else RunStatus.OK,
            )
            alerts.onRuleChecked(rule, latest.filter { query.matches(it, today) }, Instant.MAX)
        }
        for (bookmark in bookmarks) latest.cheapestOf(bookmark)?.let { alerts.onSavedChecked(bookmark, it) }
        alerts.onSourcesChecked(serverRuns.map { it.sourceId }.toSet() + connection.sourceId)
        onProgress(ScanProgress(2, 2, ""))
    }

    private fun List<FlightOffer>.cheapestOf(bookmark: SavedOffer): FlightOffer? =
        filter { it.offerKey == bookmark.offer.offerKey }.minByOrNull { it.price }

    private fun FlightOffer.toQuery() = SearchQuery(
        origins = listOf(origin),
        destinations = listOf(destination),
        exactDepart = departDate,
        exactReturn = returnDate,
        minTripDays = tripDays,
        maxTripDays = tripDays,
        directOnly = isDirect,
        airlines = setOf(airline),
    )
}

/** What to show for a rule checked by several sources: a price from any of them is a success. */
internal fun List<SourceRun>.worstStatus(): RunStatus = when {
    any { it.status == RunStatus.OK } -> RunStatus.OK
    else -> map { it.status }.firstOrNull { it.isFailure } ?: RunStatus.EMPTY
}
