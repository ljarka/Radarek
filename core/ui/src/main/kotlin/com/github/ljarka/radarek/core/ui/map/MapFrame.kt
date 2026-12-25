package com.github.ljarka.radarek.core.ui.map

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import com.github.ljarka.radarek.core.model.GeoPoint
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** The flat world is [WORLD] units wide, from -180° in the west; Mercator, as on every map on a phone. */
internal const val WORLD = 1000f
private const val HALF_CIRCLE = 180.0
private const val QUARTER_CIRCLE = 90.0

internal fun mapX(lon: Double): Float = ((lon + HALF_CIRCLE) / (2 * HALF_CIRCLE) * WORLD).toFloat()

internal fun mapY(lat: Double): Float {
    val north = ln(tan(PI / 4 + lat / QUARTER_CIRCLE * PI / 4))
    return ((0.5 - north / (2 * PI)) * WORLD).toFloat()
}

internal fun GeoPoint.onMap() = Offset(mapX(lon), mapY(lat))

internal fun geoPoint(at: Offset) = GeoPoint(
    lat = (2 * atan(exp((0.5 - at.y / WORLD) * 2 * PI)) - PI / 2) * HALF_CIRCLE / PI,
    lon = at.x / WORLD * 2 * HALF_CIRCLE - HALF_CIRCLE,
)

/** What the screen shows: the map point in its middle and how many pixels one unit takes. */
internal data class MapFrame(val center: Offset, val scale: Float) {
    fun toScreen(point: Offset, size: Size): Offset = (point - center) * scale + size.middle()

    fun toMap(point: Offset, size: Size): Offset = (point - size.middle()) / scale + center

    fun visible(size: Size) = Rect(toMap(Offset.Zero, size), toMap(Offset(size.width, size.height), size))

    /** Never past the edge of the world. */
    private fun kept(size: Size) = copy(
        center = Offset(
            kept(center.x, size.width / scale, WorldBounds.left, WorldBounds.right),
            kept(center.y, size.height / scale, WorldBounds.top, WorldBounds.bottom),
        ),
    )

    private fun kept(value: Float, span: Float, from: Float, to: Float) =
        if (span >= to - from) (from + to) / 2 else value.coerceIn(from + span / 2, to - span / 2)

    companion object {
        /** Everything people fly to, without the empty poles. */
        private val WorldBounds = Rect(0f, mapY(78.0), WORLD, mapY(-56.0))

        fun wholeWorld(size: Size) = fit(WorldBounds, size, padding = 0f, maxScale = Float.MAX_VALUE)

        /** All [points] in view, clear of what covers [top] and [bottom] pixels of the map. */
        fun fit(
            points: List<GeoPoint>,
            size: Size,
            padding: Float,
            maxScale: Float,
            top: Float = 0f,
            bottom: Float = 0f,
        ): MapFrame {
            val flat = points.map { it.onMap() }
            if (flat.isEmpty()) return wholeWorld(size)
            val clear = Size(size.width, size.height - top - bottom)
            val view = fit(flat, clear, padding, maxScale)
            return view.copy(center = view.center + Offset(0f, (bottom - top) / 2 / view.scale))
        }

        private fun fit(flat: List<Offset>, size: Size, padding: Float, maxScale: Float): MapFrame {
            val bounds = Rect(flat.minOf { it.x }, flat.minOf { it.y }, flat.maxOf { it.x }, flat.maxOf { it.y })
            val view = fit(bounds, size, padding, maxScale)
            return view.copy(scale = max(view.scale, wholeWorld(size).scale)).kept(size)
        }

        private fun fit(bounds: Rect, size: Size, padding: Float, maxScale: Float): MapFrame {
            val wide = (size.width - 2 * padding) / max(bounds.width, SMALLEST)
            val high = (size.height - 2 * padding) / max(bounds.height, SMALLEST)
            return MapFrame(bounds.center, min(min(wide, high), maxScale))
        }

        private const val SMALLEST = 0.001f
    }
}

private fun Size.middle() = Offset(width / 2, height / 2)
