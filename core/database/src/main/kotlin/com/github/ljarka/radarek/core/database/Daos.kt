package com.github.ljarka.radarek.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RewriteQueriesToDropUnusedColumns
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** A route with its trip length: what the median is computed for. */
data class HistoryPrice(val airline: String, val returnDate: String?, val pricePln: Double, val fetchedAt: Long)

/** The lowest price of an airline in one hour; [hour] counts from 1970. */
data class HourlyLow(val hour: Long, val airline: String, val roundTrip: Boolean, val pricePln: Double)

/** The lowest price of a route on one day; [day] counts from 1970. */
data class DailyLow(val day: Long, val pricePln: Double)

/** The conditions of one rule on `price_history`, spelled out because Room checks each query on its own. */
private const val RULE_FILTER = "origin IN (:origins) AND (:anywhere OR destination IN (:destinations)) " +
    "AND (returnDate IS NULL OR tripDays BETWEEN :minDays AND :maxDays) AND (NOT :directOnly OR isDirect) " +
    "AND (:anyAirline OR airline IN (:airlines)) AND (:departDate IS NULL OR departDate = :departDate) " +
    "AND (:anyDepartDay OR strftime('%w', departDate) IN (:departDays)) " +
    "AND (:anyReturnDay OR returnDate IS NULL OR strftime('%w', returnDate) IN (:returnDays)) " +
    "AND (:openJaw OR (returnFrom IS NULL AND returnTo IS NULL)) " +
    "AND (:separateTickets OR ticketsJson IS NULL) " +
    "AND (returnTo IS NULL OR returnTo IN (:origins)) " +
    "AND (departTime IS NULL OR CAST(substr(departTime, 1, 2) AS INTEGER) BETWEEN :departFrom AND :departLast) " +
    "AND (returnTime IS NULL OR CAST(substr(returnTime, 1, 2) AS INTEGER) BETWEEN :returnFrom AND :returnLast) " +
    "AND (source = 'fake') = :test AND fetchedAt >= :since"

@Dao
interface PriceHistoryDao {
    /** A reading that is already there is left alone. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rows: List<PriceHistoryEntity>)

    /** Prices of one route and trip length since [since]; test data only when [test] is set, and then nothing else. */
    @Query(
        "SELECT airline, returnDate, pricePln, fetchedAt FROM price_history WHERE origin = :origin " +
            "AND destination = :destination AND tripDays = :tripDays AND fetchedAt >= :since " +
            "AND returnFrom IS NULL AND returnTo IS NULL AND ticketsJson IS NULL " +
            "AND (source = 'fake') = :test ORDER BY fetchedAt",
    )
    suspend fun routePrices(
        origin: String,
        destination: String,
        tripDays: Int,
        since: Long,
        test: Boolean,
    ): List<HistoryPrice>

    /** The lowest return price of a route on every day it was read. */
    @Query(
        "SELECT fetchedAt / 86400000 AS day, MIN(pricePln) AS pricePln FROM price_history WHERE origin = :origin " +
            "AND destination = :destination AND returnDate IS NOT NULL AND returnFrom IS NULL AND returnTo IS NULL " +
            "AND ticketsJson IS NULL AND (source = 'fake') = :test GROUP BY day ORDER BY day",
    )
    suspend fun routeDays(origin: String, destination: String, test: Boolean): List<DailyLow>

    /** Return trips of a route still ahead, by the newest reading of each, cheapest first. */
    @RewriteQueriesToDropUnusedColumns
    @Query(
        "SELECT *, MAX(fetchedAt) FROM price_history WHERE origin = :origin AND destination = :destination " +
            "AND returnDate IS NOT NULL AND (source = 'fake') = :test AND fetchedAt >= :since " +
            "AND departDate > :today GROUP BY offerKey ORDER BY pricePln LIMIT 20",
    )
    suspend fun routeTrips(
        origin: String,
        destination: String,
        test: Boolean,
        since: Long,
        today: String,
    ): List<PriceHistoryEntity>

    /** The newest reading of every flight still to depart between the given places. */
    @RewriteQueriesToDropUnusedColumns
    @Query(
        "SELECT *, MAX(fetchedAt) FROM price_history WHERE origin IN (:origins) AND " +
            "(:anywhere OR destination IN (:destinations)) AND (source = 'fake') = :test AND fetchedAt >= :since " +
            "AND departDate > :today GROUP BY offerKey",
    )
    suspend fun queryPrices(
        origins: List<String>,
        anywhere: Boolean,
        destinations: List<String>,
        test: Boolean,
        since: Long,
        today: String,
    ): List<PriceHistoryEntity>

    @Query("SELECT * FROM price_history WHERE offerKey = :offerKey ORDER BY fetchedAt")
    fun observeOffer(offerKey: String): Flow<List<PriceHistoryEntity>>

    @Query("SELECT * FROM price_history WHERE offerKey = :offerKey ORDER BY fetchedAt DESC, id DESC LIMIT 1")
    suspend fun latest(offerKey: String): PriceHistoryEntity?

    /** Weekdays are SQLite's: `0` is Sunday. */
    @Query(
        "SELECT fetchedAt / 3600000 AS hour, airline, returnDate IS NOT NULL AS roundTrip, " +
            "MIN(pricePln) AS pricePln FROM price_history WHERE $RULE_FILTER " +
            "GROUP BY hour, airline, roundTrip ORDER BY hour",
    )
    fun observeRuleLows(
        origins: List<String>,
        anywhere: Boolean,
        destinations: List<String>,
        minDays: Int,
        maxDays: Int,
        directOnly: Boolean,
        anyAirline: Boolean,
        airlines: List<String>,
        departDate: String?,
        anyDepartDay: Boolean,
        departDays: List<String>,
        anyReturnDay: Boolean,
        returnDays: List<String>,
        openJaw: Boolean,
        separateTickets: Boolean,
        departFrom: Int,
        departLast: Int,
        returnFrom: Int,
        returnLast: Int,
        test: Boolean,
        since: Long,
    ): Flow<List<HourlyLow>>

    /** For each airline the cheapest flight still to depart, going by the newest reading of every flight. */
    @RewriteQueriesToDropUnusedColumns
    @Query(
        "SELECT *, MIN(pricePln) FROM (SELECT *, MAX(fetchedAt) FROM price_history " +
            "WHERE $RULE_FILTER AND departDate > :today GROUP BY offerKey) GROUP BY airline, returnDate IS NOT NULL",
    )
    fun observeRuleCheapest(
        origins: List<String>,
        anywhere: Boolean,
        destinations: List<String>,
        minDays: Int,
        maxDays: Int,
        directOnly: Boolean,
        anyAirline: Boolean,
        airlines: List<String>,
        departDate: String?,
        anyDepartDay: Boolean,
        departDays: List<String>,
        anyReturnDay: Boolean,
        returnDays: List<String>,
        openJaw: Boolean,
        separateTickets: Boolean,
        departFrom: Int,
        departLast: Int,
        returnFrom: Int,
        returnLast: Int,
        test: Boolean,
        since: Long,
        today: String,
    ): Flow<List<PriceHistoryEntity>>

    /** Forgets old prices, except those of favourites. */
    @Query(
        "DELETE FROM price_history WHERE fetchedAt < :before AND offerKey NOT IN (SELECT offerKey FROM saved_offers)",
    )
    suspend fun deleteOlderThan(before: Long)

    @Query("DELETE FROM price_history WHERE source = 'fake'")
    suspend fun deleteTestData()
}

@Dao
interface SavedOfferDao {
    @Query("SELECT * FROM saved_offers ORDER BY savedAt DESC")
    fun observeAll(): Flow<List<SavedOfferEntity>>

    @Query("SELECT * FROM saved_offers WHERE status = :status")
    suspend fun withStatus(status: String): List<SavedOfferEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(offer: SavedOfferEntity): Long

    @Update
    suspend fun update(offer: SavedOfferEntity)

    @Query("DELETE FROM saved_offers WHERE offerKey GLOB 'TEST_*'")
    suspend fun deleteTestData()

    @Query("DELETE FROM saved_offers WHERE offerKey = :offerKey")
    suspend fun delete(offerKey: String)
}

@Dao
interface WatchRuleDao {
    @Query("SELECT * FROM watch_rules ORDER BY id DESC")
    fun observeAll(): Flow<List<WatchRuleEntity>>

    @Query("SELECT * FROM watch_rules ORDER BY id")
    suspend fun all(): List<WatchRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: WatchRuleEntity): Long

    @Update
    suspend fun update(rule: WatchRuleEntity)

    @Query("UPDATE watch_rules SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE watch_rules SET lastCheckedAt = :at, lastStatus = :status WHERE id = :id")
    suspend fun setChecked(id: Long, at: Long, status: String)

    @Query("UPDATE watch_rules SET lastStatus = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: String)

    @Query("DELETE FROM watch_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface AlertLogDao {
    @Query("SELECT * FROM alert_log ORDER BY lastSentAt DESC, id DESC LIMIT 500")
    fun observeRecent(): Flow<List<AlertLogEntity>>

    @Query("SELECT * FROM alert_log WHERE offerKey = :offerKey ORDER BY lastSentAt DESC, id DESC LIMIT 1")
    suspend fun lastFor(offerKey: String): AlertLogEntity?

    /** The last alert about the target price of a favourite: the only `DEAL` ones without a rule. */
    @Query(
        "SELECT * FROM alert_log WHERE offerKey = :offerKey AND watchRuleId IS NULL AND alertType = 'DEAL' " +
            "ORDER BY lastSentAt DESC, id DESC LIMIT 1",
    )
    suspend fun lastTargetFor(offerKey: String): AlertLogEntity?

    @Query("SELECT * FROM alert_log WHERE alertType = :type AND lastSentAt > :after ORDER BY lastSentAt DESC, id DESC")
    suspend fun sentAfter(type: String, after: Long): List<AlertLogEntity>

    @Insert
    suspend fun insert(alert: AlertLogEntity): Long

    @Query("DELETE FROM alert_log WHERE offerKey GLOB 'TEST_*' OR offerKey = 'fake'")
    suspend fun deleteTestData()

    @Query("UPDATE alert_log SET muted = :muted WHERE offerKey = :offerKey")
    suspend fun setMuted(offerKey: String, muted: Boolean)
}

@Dao
interface SourceRunDao {
    @Insert
    suspend fun insertAll(runs: List<SourceRunEntity>)

    @Query("SELECT * FROM source_runs WHERE sourceId = :sourceId ORDER BY ranAt DESC, id DESC LIMIT 20")
    suspend fun recent(sourceId: String): List<SourceRunEntity>

    @Query("SELECT EXISTS (SELECT 1 FROM source_runs WHERE sourceId = :sourceId AND status = 'OK' AND ranAt > :after)")
    suspend fun workedAfter(sourceId: String, after: Long): Boolean

    @Query("SELECT * FROM source_runs WHERE id IN (SELECT MAX(id) FROM source_runs GROUP BY sourceId)")
    fun observeLatest(): Flow<List<SourceRunEntity>>

    @Query("DELETE FROM source_runs WHERE sourceId = 'fake'")
    suspend fun deleteTestData()

    @Query("DELETE FROM source_runs WHERE ranAt < :before")
    suspend fun deleteOlderThan(before: Long)
}

@Dao
interface IdeaDao {
    @Query("SELECT * FROM ideas ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<IdeaEntity>>

    @Query("SELECT * FROM ideas")
    suspend fun all(): List<IdeaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(ideas: List<IdeaEntity>)

    @Query("DELETE FROM ideas WHERE id = :id")
    suspend fun delete(id: String)
}
