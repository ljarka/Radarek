package com.github.ljarka.radarek.core.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Every price ever seen: rows are added, never updated, because the median needs the history. */
@Entity(
    tableName = "price_history",
    indices = [
        Index("origin", "destination", "tripDays", "fetchedAt"),
        // One reading is stored once, also when the server sends it again.
        Index("offerKey", "fetchedAt", "source", unique = true),
    ],
)
data class PriceHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Source id; `fake` for test data, which is kept out of every real statistic. */
    val source: String,
    val offerKey: String,
    val origin: String,
    val destination: String,
    val departDate: String,
    val returnDate: String?,
    val departTime: String?,
    val returnTime: String?,
    val tripDays: Int,
    val airline: String,
    val stops: Int,
    val isDirect: Boolean,
    val pricePln: Double,
    val originalPrice: Double?,
    val originalCurrency: String?,
    val baggageEstimatePln: Double,
    val bookingUrl: String,
    val fetchedAt: Long,
    val returnFrom: String?,
    val returnTo: String?,
    val returnBookingUrl: String?,
    val foundOn: String?,
    /** Separate tickets of a joined trip; null for a trip on one ticket. */
    val ticketsJson: String?,
)

@Entity(tableName = "saved_offers", indices = [Index("offerKey", unique = true)])
data class SavedOfferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val offerKey: String,
    val status: String,
    val note: String,
    val savedAt: Long,
    val snapshotJson: String,
    val alertTargetPricePln: Double?,
)

@Entity(tableName = "watch_rules")
data class WatchRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val originsJson: String,
    val destinationsJson: String,
    val tripDaysJson: String,
    val departWeekdaysJson: String,
    val returnWeekdaysJson: String,
    val airlinesJson: String,
    val monthsAhead: Int,
    val exactDepart: String?,
    val exactReturn: String?,
    val directOnly: Boolean,
    val maxPricePln: Double,
    val includeBaggageInAlert: Boolean,
    val minDropVsMedianPct: Int,
    val cooldownHours: Int,
    val enabled: Boolean,
    val lastCheckedAt: Long?,
    val lastStatus: String?,
    @ColumnInfo(defaultValue = "0") val departFromHour: Int,
    @ColumnInfo(defaultValue = "24") val departToHour: Int,
    @ColumnInfo(defaultValue = "0") val returnFromHour: Int,
    @ColumnInfo(defaultValue = "24") val returnToHour: Int,
    @ColumnInfo(defaultValue = "0") val openJaw: Boolean,
    @ColumnInfo(defaultValue = "0") val separateTickets: Boolean,
)

/** Notifications that were sent, newest last. [offerKey] is a source id for `HEALTH` rows. */
@Entity(tableName = "alert_log", indices = [Index("offerKey", "lastSentAt")])
data class AlertLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val offerKey: String,
    val watchRuleId: Long?,
    val alertType: String,
    val title: String,
    val message: String,
    val lastPricePln: Double?,
    val medianPricePln: Double?,
    val bookingUrl: String?,
    val lastSentAt: Long,
    val muted: Boolean,
)

@Entity(tableName = "source_runs", indices = [Index("sourceId", "ranAt")])
data class SourceRunEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceId: String,
    val status: String,
    val offersFound: Int,
    val httpCode: Int?,
    val errorMessage: String?,
    val ranAt: Long,
    val durationMs: Long,
)

/** The user's ideas for the app. The phone owns the text, the server owns [status] and [reply]. */
@Entity(tableName = "ideas")
data class IdeaEntity(
    @PrimaryKey val id: String,
    val text: String,
    val status: String,
    val reply: String?,
    val createdAt: Long,
    val deleted: Boolean,
    val synced: Boolean,
)
