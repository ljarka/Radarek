package com.github.ljarka.radarek.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** A route with its trip length: what the median is computed for. */
data class HistoryPrice(val airline: String, val returnDate: String?, val pricePln: Double, val fetchedAt: Long)

@Dao
interface PriceHistoryDao {
    @Insert
    suspend fun insertAll(rows: List<PriceHistoryEntity>)

    /** Prices of one route and trip length since [since]; test data only when [test] is set, and then nothing else. */
    @Query(
        "SELECT airline, returnDate, pricePln, fetchedAt FROM price_history WHERE origin = :origin " +
            "AND destination = :destination AND tripDays = :tripDays AND fetchedAt >= :since " +
            "AND (source = 'fake') = :test ORDER BY fetchedAt",
    )
    suspend fun routePrices(
        origin: String,
        destination: String,
        tripDays: Int,
        since: Long,
        test: Boolean,
    ): List<HistoryPrice>

    @Query("SELECT * FROM price_history WHERE offerKey = :offerKey ORDER BY fetchedAt")
    fun observeOffer(offerKey: String): Flow<List<PriceHistoryEntity>>

    @Query("SELECT * FROM price_history WHERE offerKey = :offerKey ORDER BY fetchedAt DESC, id DESC LIMIT 1")
    suspend fun latest(offerKey: String): PriceHistoryEntity?

    @Query(
        "SELECT * FROM price_history WHERE origin IN (:origins) AND fetchedAt >= :since " +
            "AND (source = 'fake') = :test ORDER BY fetchedAt",
    )
    fun observeFrom(origins: List<String>, since: Long, test: Boolean): Flow<List<PriceHistoryEntity>>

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

    @Query("DELETE FROM watch_rules WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface AlertLogDao {
    @Query("SELECT * FROM alert_log ORDER BY lastSentAt DESC, id DESC LIMIT 500")
    fun observeRecent(): Flow<List<AlertLogEntity>>

    @Query("SELECT * FROM alert_log WHERE offerKey = :offerKey ORDER BY lastSentAt DESC, id DESC LIMIT 1")
    suspend fun lastFor(offerKey: String): AlertLogEntity?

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
