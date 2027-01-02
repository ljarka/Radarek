package com.github.ljarka.radarek.core.ui.map

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.ui.R
import java.text.Collator
import java.util.Locale
import org.json.JSONArray

enum class StayAreaKind { REGION, CITY }

/** A region or a city to stay in. The server has the same list (`server/radarek/stay_areas.json`). */
class StayArea internal constructor(
    val id: String,
    val name: String,
    val kind: StayAreaKind,
    private val rings: List<FloatArray>,
    /** Where its name or price fits best. */
    val middle: GeoPoint,
    /** Looked at every day. Other regions are big and can only be searched. */
    val deals: Boolean,
) {
    internal val land = Land(null, rings)

    val corners: List<GeoPoint> by lazy {
        listOf(geoPoint(land.bounds.topLeft), geoPoint(land.bounds.bottomRight))
    }
}

class StayAreas private constructor(val all: List<StayArea>) {
    private val byId = all.associateBy { it.id }

    operator fun get(id: String): StayArea? = byId[id]

    fun of(kind: StayAreaKind): List<StayArea> = all.filter { it.kind == kind }

    /** Regions with prices that the server looks for by itself. */
    val withDeals: List<StayArea> = all.filter { it.deals }

    fun name(id: String): String = byId[id]?.name ?: id

    companion object {
        @Volatile private var read: StayAreas? = null

        fun of(context: Context): StayAreas = read ?: load(context).also { read = it }

        private fun load(context: Context): StayAreas {
            val text = context.resources.openRawResource(R.raw.stay_areas).use { it.readBytes().decodeToString() }
            val list = JSONArray(text)
            val areas = List(list.length()) { index ->
                val area = list.getJSONObject(index)
                val rings = area.getJSONArray("rings")
                val biggestFirst = List(rings.length()) { ring(rings.getJSONArray(it)) }.sortedByDescending { it.size }
                val at = area.optJSONArray("at")
                StayArea(
                    area.getString("id"),
                    area.getString("name"),
                    StayAreaKind.valueOf(area.getString("kind")),
                    biggestFirst,
                    at?.let { GeoPoint(it.getDouble(0), it.getDouble(1)) }
                        ?: geoPoint(Land(null, biggestFirst).bounds.center),
                    area.optBoolean("deals"),
                )
            }
            val polish = Collator.getInstance(Locale.forLanguageTag("pl"))
            return StayAreas(areas.sortedWith { one, other -> polish.compare(one.name, other.name) })
        }

        private fun ring(numbers: JSONArray) = FloatArray(numbers.length()) {
            if (it % 2 == 0) mapX(numbers.getDouble(it)) else mapY(numbers.getDouble(it))
        }
    }
}

@Composable
fun rememberStayAreas(): StayAreas {
    val context = LocalContext.current
    return remember { StayAreas.of(context) }
}
