package com.github.ljarka.radarek.core.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.github.ljarka.radarek.core.database.RadarekDatabase
import com.github.ljarka.radarek.core.model.HourRange
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Prices and rules from the released version 0.1.0 must survive an update. */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun rulesAndPricesOfVersion1AreKept() = runBlocking {
        createVersion1()
        val database = Room.databaseBuilder(context, RadarekDatabase::class.java, RadarekDatabase.NAME).build()
        val rule = database.watchRules().all().single().toModel()
        assertEquals("Malta", rule.name)
        assertEquals(HourRange(), rule.departHours)
        assertEquals(false, rule.separateTickets)
        assertEquals(199.0, database.priceHistory().latest("KEY")?.pricePln)
        database.close()
    }

    private fun createVersion1() {
        val folder = "../database/schemas/com.github.ljarka.radarek.core.database.RadarekDatabase"
        val schema = Json.parseToJsonElement(
            File(folder, "1.json").readText(),
        ).jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(RadarekDatabase.NAME).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            schema.getValue("entities").jsonArray.map { it.jsonObject }.forEach { entity ->
                val table = entity.getValue("tableName").jsonPrimitive.content
                val indices = entity["indices"]?.jsonArray.orEmpty().map { it.jsonObject }
                (listOf(entity) + indices).forEach {
                    db.execSQL(it.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.execSQL(
                "INSERT INTO watch_rules (name, originsJson, destinationsJson, tripDaysJson, departWeekdaysJson, " +
                    "returnWeekdaysJson, airlinesJson, monthsAhead, directOnly, maxPricePln, includeBaggageInAlert, " +
                    "minDropVsMedianPct, cooldownHours, enabled) " +
                    "VALUES ('Malta', '[\"POZ\"]', '[\"MLA\"]', '[3]', '[]', '[]', '[]', 3, 1, 250, 0, 25, 48, 1)",
            )
            db.execSQL(
                "INSERT INTO price_history (source, offerKey, origin, destination, departDate, tripDays, airline, " +
                    "stops, isDirect, pricePln, baggageEstimatePln, bookingUrl, fetchedAt) " +
                    "VALUES ('ryanair', 'KEY', 'POZ', 'MLA', '2027-02-01', 3, 'FR', 0, 1, 199, 0, '', 1)",
            )
            db.version = 1
        }
    }
}
