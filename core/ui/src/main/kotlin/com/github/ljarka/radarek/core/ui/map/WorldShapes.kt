package com.github.ljarka.radarek.core.ui.map

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import com.github.ljarka.radarek.core.model.AirportGroup
import com.github.ljarka.radarek.core.model.Regions
import com.github.ljarka.radarek.core.ui.R
import java.io.InputStream
import java.nio.ByteBuffer

/** One piece of land. [zone] is a name from [Regions.zones], or null where there is no airport to choose. */
internal class Land(val zone: String?, private val rings: List<FloatArray>) {
    val bounds: Rect = rings.first().let { ring ->
        val xs = ring.indices.step(2).map { ring[it] }
        val ys = ring.indices.step(2).map { ring[it + 1] }
        Rect(xs.min(), ys.min(), xs.max(), ys.max())
    }

    val path: Path by lazy(LazyThreadSafetyMode.NONE) {
        Path().apply {
            fillType = PathFillType.EvenOdd
            rings.forEach { ring ->
                moveTo(ring[0], ring[1])
                for (i in 2 until ring.size step 2) lineTo(ring[i], ring[i + 1])
                close()
            }
        }
    }

    /** Closed rings: the first point comes back at the end. */
    val outlines: List<List<Offset>>
        get() = rings.map { ring ->
            ring.indices.step(2).map { Offset(ring[it], ring[it + 1]) }.let { it + it.first() }
        }

    operator fun contains(point: Offset): Boolean {
        if (!bounds.contains(point)) return false
        var inside = false
        rings.forEach { ring ->
            var j = ring.size - 2
            for (i in ring.indices step 2) {
                val crosses = (ring[i + 1] > point.y) != (ring[j + 1] > point.y)
                val slope = (ring[j] - ring[i]) / (ring[j + 1] - ring[i + 1])
                if (crosses && point.x < slope * (point.y - ring[i + 1]) + ring[i]) inside = !inside
                j = i
            }
        }
        return inside
    }
}

/** Where to write the name of a zone, and how big the zone is. */
internal class ZoneMark(val at: Offset, val size: Float)

/** Shapes of the world shipped with the app, so the map works offline and tells nobody what is looked at. */
internal class WorldShapes(val marks: Map<String, ZoneMark>, val lands: List<Land>) {
    /** Slow the first time: ask for it away from the main thread. */
    val borders: List<Border> by lazy { bordersOf(lands) }

    fun landAt(point: Offset): Land? = lands.firstOrNull { it.zone != null && point in it }

    /** The middle of a group; a country is named on its mainland. */
    fun markOf(group: AirportGroup): Offset? {
        marks[group.name]?.let { return it.at }
        val own = marks.filterKeys { group.airports.containsAll(Regions.zones[it].orEmpty()) }.values
        val size = own.sumOf { it.size.toDouble() }.toFloat()
        return if (own.isEmpty()) null else own.fold(Offset.Zero) { sum, mark -> sum + mark.at * (mark.size / size) }
    }

    companion object {
        @Volatile private var fine: WorldShapes? = null

        @Volatile private var coarse: WorldShapes? = null

        fun fine(context: Context) = fine ?: read(context, R.raw.world_fine).also { fine = it }

        fun coarse(context: Context) = coarse ?: read(context, R.raw.world_coarse).also { coarse = it }

        private fun read(context: Context, id: Int) = context.resources.openRawResource(id).use(::read)

        /** The format is written by scripts/world-map/build.js. */
        fun read(input: InputStream): WorldShapes {
            val data = ByteBuffer.wrap(input.readBytes())
            val names = List(data.short.toInt()) {
                val name = ByteArray(data.short.toInt()).also { data.get(it) }.decodeToString()
                name to ZoneMark(Offset(data.x(), data.y()), data.short.toFloat())
            }
            val lands = List(data.short.toInt()) {
                val zone = names.getOrNull(data.short.toInt())?.first
                Land(
                    zone,
                    List(data.short.toInt()) {
                        FloatArray(data.short.toInt() * 2) { if (it % 2 == 0) data.x() else data.y() }
                    },
                )
            }
            return WorldShapes(names.toMap(), lands)
        }

        private fun ByteBuffer.x() = mapX(short / HUNDREDTHS)

        private fun ByteBuffer.y() = mapY(short / HUNDREDTHS)

        private const val HUNDREDTHS = 100.0
    }
}
