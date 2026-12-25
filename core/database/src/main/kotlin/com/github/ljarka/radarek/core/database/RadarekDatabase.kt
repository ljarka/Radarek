package com.github.ljarka.radarek.core.database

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
    version = 1,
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
