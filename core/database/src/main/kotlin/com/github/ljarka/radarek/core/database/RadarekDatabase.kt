package com.github.ljarka.radarek.core.database

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        PriceHistoryEntity::class,
        SavedOfferEntity::class,
        WatchRuleEntity::class,
        AlertLogEntity::class,
        SourceRunEntity::class,
        IdeaEntity::class,
    ],
    version = 3,
    // Users keep their prices and rules: every change needs a step here (schemas/ has the earlier versions).
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class RadarekDatabase : RoomDatabase() {
    abstract fun priceHistory(): PriceHistoryDao

    abstract fun savedOffers(): SavedOfferDao

    abstract fun watchRules(): WatchRuleDao

    abstract fun alertLog(): AlertLogDao

    abstract fun sourceRuns(): SourceRunDao

    abstract fun ideas(): IdeaDao

    companion object {
        const val NAME = "radarek.db"
    }
}
