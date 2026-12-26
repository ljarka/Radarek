package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.database.AlertLogDao
import com.github.ljarka.radarek.core.database.AlertLogEntity
import com.github.ljarka.radarek.core.database.PriceHistoryDao
import com.github.ljarka.radarek.core.database.SavedOfferDao
import com.github.ljarka.radarek.core.database.SavedOfferEntity
import com.github.ljarka.radarek.core.database.SourceRunDao
import com.github.ljarka.radarek.core.database.SourceRunEntity
import com.github.ljarka.radarek.core.database.WatchRuleDao
import com.github.ljarka.radarek.core.database.WatchRuleEntity
import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.WatchRule
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

@Singleton
class SavedOfferRepository @Inject constructor(private val dao: SavedOfferDao, private val clock: Clock) {
    val offers: Flow<List<SavedOffer>> = dao.observeAll().map { rows -> rows.map(SavedOfferEntity::toModel) }

    fun observe(offerKey: String): Flow<SavedOffer?> = offers.map { all -> all.find { it.offer.offerKey == offerKey } }

    /** Saving an offer twice keeps the first bookmark with its note. */
    suspend fun save(offer: FlightOffer) {
        dao.insert(SavedOffer(offer = offer, savedAt = clock.instant()).toEntity())
    }

    suspend fun update(offer: SavedOffer) = dao.update(offer.toEntity())

    suspend fun remove(offerKey: String) = dao.delete(offerKey)

    /** Puts a removed bookmark back as it was. */
    suspend fun restore(offer: SavedOffer) {
        dao.insert(offer.toEntity())
    }

    suspend fun monitored(): List<SavedOffer> =
        dao.withStatus(SavedStatus.MONITORED.name).map(SavedOfferEntity::toModel)
}

@Singleton
class WatchRepository @Inject constructor(private val dao: WatchRuleDao) {
    /** A rule prepared by another screen for the editor, not saved yet. */
    private val prepared = AtomicReference<WatchRule?>()

    fun prepare(rule: WatchRule) = prepared.set(rule)

    fun takePrepared(): WatchRule? = prepared.getAndSet(null)

    val rules: Flow<List<WatchRule>> = dao.observeAll().map { rows -> rows.map(WatchRuleEntity::toModel) }

    fun observe(id: Long): Flow<WatchRule?> = rules.map { all -> all.find { it.id == id } }

    suspend fun all(): List<WatchRule> = dao.all().map(WatchRuleEntity::toModel)

    /** Adds the rule, or updates it when it already has an id. Returns the id. */
    suspend fun save(rule: WatchRule): Long = if (rule.id == 0L) {
        dao.insert(rule.toEntity())
    } else {
        dao.update(rule.toEntity())
        rule.id
    }

    suspend fun setEnabled(id: Long, enabled: Boolean) = dao.setEnabled(id, enabled)

    suspend fun setChecked(id: Long, at: Instant, status: RunStatus) =
        dao.setChecked(id, at.toEpochMilli(), status.name)

    /** The rule could not be checked: its prices stay as old as they were. */
    suspend fun setNotChecked(id: Long, status: RunStatus) = dao.setStatus(id, status.name)

    suspend fun remove(id: Long) = dao.delete(id)
}

@Singleton
class AlertRepository @Inject constructor(private val dao: AlertLogDao) {
    val alerts: Flow<List<AlertEntry>> = dao.observeRecent().map { rows -> rows.map(AlertLogEntity::toModel) }

    suspend fun lastFor(subjectKey: String): AlertEntry? = dao.lastFor(subjectKey)?.toModel()

    suspend fun lastTargetFor(offerKey: String): AlertEntry? = dao.lastTargetFor(offerKey)?.toModel()

    /** Newest first. */
    suspend fun sentAfter(type: AlertType, after: Instant): List<AlertEntry> =
        dao.sentAfter(type.name, after.toEpochMilli()).map(AlertLogEntity::toModel)

    suspend fun add(alert: AlertEntry): Long = dao.insert(alert.toEntity())

    suspend fun setMuted(subjectKey: String, muted: Boolean) = dao.setMuted(subjectKey, muted)
}

@Singleton
class SourceRunRepository @Inject constructor(private val dao: SourceRunDao, private val clock: Clock) {
    /** The newest run of every source, by source id. */
    val latest: Flow<Map<String, SourceRun>> =
        dao.observeLatest().map { rows -> rows.map(SourceRunEntity::toModel).associateBy { it.sourceId } }

    /** Newest first. */
    suspend fun recent(sourceId: String): List<SourceRun> = dao.recent(sourceId).map(SourceRunEntity::toModel)

    suspend fun workedAfter(sourceId: String, at: Instant): Boolean = dao.workedAfter(sourceId, at.toEpochMilli())

    suspend fun record(runs: List<SourceRun>) {
        dao.insertAll(runs.map(SourceRun::toEntity))
        dao.deleteOlderThan((clock.instant() - KEEP).toEpochMilli())
    }

    private companion object {
        val KEEP: Duration = Duration.ofDays(30)
    }
}

/** Removes everything made up, so nothing invented stays after test data is switched off. */
class TestDataCleaner @Inject constructor(
    private val prices: PriceHistoryDao,
    private val saved: SavedOfferDao,
    private val alerts: AlertLogDao,
    private val runs: SourceRunDao,
) {
    suspend fun clean() {
        prices.deleteTestData()
        saved.deleteTestData()
        alerts.deleteTestData()
        runs.deleteTestData()
    }
}
