package com.github.ljarka.radarek.core.ui.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.ui.component.LocalOnline
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import kotlinx.coroutines.delay
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.coalesce
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private const val AREA = "radarek-area"
private const val PINS = "radarek-pins"
private const val ID = "id"
private const val IMAGE = "image"
private const val ORDER = "order"
private const val CLOSEST_START = 12.0
private const val CLOSEST = 16.0
private const val RETRY_MS = 60_000L
private val Around = 44.dp
private val Finger = 6.dp

/** One place on the map with its price. */
data class StayPin(val id: String, val text: String, val at: GeoPoint, val strong: Boolean = false)

/**
 * A map to look around: streets and towns from OpenFreeMap (ADR 0008) with prices of places. Where there is no room for
 * all [pins], the first ones stay, and others come out closer up. Nothing is drawn under [top] and [bottom].
 */
@Composable
fun StaysMap(
    pins: List<StayPin>,
    areas: List<StayArea>,
    description: String,
    modifier: Modifier = Modifier,
    top: Dp = 0.dp,
    bottom: Dp = 0.dp,
    fadeTo: Color? = null,
    onTap: (String) -> Unit = {},
) {
    val start = remember(areas, pins.isEmpty()) {
        areas.flatMap { it.corners }.ifEmpty { pins.map { it.at } }
    }
    Box(modifier.semantics { contentDescription = description }) {
        if (LocalInspectionMode.current || start.isEmpty()) {
            Preview(pins, areas, start, top, bottom)
        } else {
            Live(pins, areas, start, top, bottom, onTap)
        }
        if (fadeTo != null) Canvas(Modifier.fillMaxSize()) { drawFade(fadeTo, top.toPx(), bottom.toPx()) }
    }
}

@Composable
private fun Live(
    pins: List<StayPin>,
    areas: List<StayArea>,
    start: List<GeoPoint>,
    top: Dp,
    bottom: Dp,
    onTap: (String) -> Unit,
) {
    val context = LocalContext.current
    val density = context.resources.displayMetrics.density
    val paint = mapPaint(RouteEnd.TO)
    val colors = MaterialTheme.colorScheme
    val dark = paint.ring.luminance() < 0.5f
    val ink = PinInk(
        colors.surfaceContainerLow.toArgb(),
        colors.onSurface.toArgb(),
        paint.accent.toArgb(),
        colors.onSecondary.toArgb(),
        colors.outline.toArgb(),
    )
    val currentOnTap by rememberUpdatedState(onTap)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var style by remember { mutableStateOf<Style?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    val view = remember {
        mapView(context).apply {
            addOnDidFailLoadingMapListener { failed = true }
            getMapAsync { ready ->
                ready.setMaxZoomPreference(CLOSEST)
                ready.addOnMapClickListener { at ->
                    val here = ready.projection.toScreenLocation(at)
                    val reach = Finger.value * density
                    val box = RectF(here.x - reach, here.y - reach, here.x + reach, here.y + reach)
                    ready.queryRenderedFeatures(box, PINS).firstOrNull()?.getStringProperty(ID)?.let(currentOnTap)
                    true
                }
                map = ready
            }
        }
    }
    FollowLifecycle(LocalLifecycleOwner.current.lifecycle, view) {}
    LaunchedEffect(map, dark, attempt) {
        val ready = map ?: return@LaunchedEffect
        style = null
        failed = false
        ready.setStyle(if (dark) DARK_STYLE else LIGHT_STYLE) {
            it.addRadarekLayers(areas, paint, offline = false)
            style = it
        }
    }
    LaunchedEffect(map, failed) {
        if (!failed) return@LaunchedEffect
        if (style == null) {
            map?.setStyle(emptyStyle()) {
                it.addRadarekLayers(areas, paint, offline = true)
                style = it
            }
        }
        delay(RETRY_MS)
        attempt++
    }
    val online = LocalOnline.current
    LaunchedEffect(online) { if (online && failed) attempt++ }
    LaunchedEffect(style, pins, ink) { style?.takeIf { it.isFullyLoaded }?.showPins(pins, ink, context) }
    LaunchedEffect(map, start) {
        map?.let { ready ->
            view.post {
                val edge = (Around.value * density).toInt()
                val padding = intArrayOf(
                    edge,
                    edge / 2 + (top.value * density).toInt(),
                    edge,
                    edge / 2 + (bottom.value * density).toInt(),
                )
                val places = start.map { LatLng(it.lat, it.lon) }
                val camera = places.takeIf { it.distinct().size > 1 }?.let {
                    ready.getCameraForLatLngBounds(LatLngBounds.Builder().includes(it).build(), padding)
                }
                ready.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(
                        camera?.target ?: places.first(),
                        minOf(camera?.zoom ?: CLOSEST_START, CLOSEST_START),
                    ),
                )
            }
        }
    }
    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
}

private fun Style.addRadarekLayers(areas: List<StayArea>, paint: MapPaint, offline: Boolean) {
    if (offline) addLayer(BackgroundLayer("$AREA-land").withProperties(backgroundColor(paint.colors.land.toArgb())))
    addSource(GeoJsonSource(AREA, FeatureCollection.fromFeatures(areas.map { it.toFeature() })))
    if (offline) addLayer(FillLayer("$AREA-fill", AREA).withProperties(fillColor(paint.chosenLand.toArgb())))
    addLayer(LineLayer(AREA, AREA).withProperties(lineColor(paint.accent.toArgb()), lineWidth(EDGE_DP)))
    addSource(GeoJsonSource(PINS))
    addLayer(
        SymbolLayer(PINS, PINS).withProperties(
            iconImage(get(IMAGE)),
            iconAllowOverlap(false),
            symbolSortKey(get(ORDER)),
        ),
    )
    layers.filterIsInstance<SymbolLayer>().filter { it.sourceLayer == "place" }.forEach {
        it.setProperties(
            textField(coalesce(get("name:pl"), get("name"))),
        )
    }
}

private fun StayArea.toFeature() = Feature.fromGeometry(
    Polygon.fromLngLats(
        land.outlines.take(1).map { ring ->
            ring.map { at -> geoPoint(at).let { Point.fromLngLat(it.lon, it.lat) } }
        },
    ),
)

private data class PinInk(val paper: Int, val text: Int, val strong: Int, val onStrong: Int, val edge: Int)

private fun Style.showPins(pins: List<StayPin>, ink: PinInk, context: Context) {
    val density = context.resources.displayMetrics.density
    // The same price is the same picture.
    pins.map { it.text to it.strong }.distinct().forEach { (text, strong) ->
        addImage(imageName(text, strong), pinPicture(text, strong, ink, density))
    }
    getSourceAs<GeoJsonSource>(PINS)?.setGeoJson(
        FeatureCollection.fromFeatures(
            pins.mapIndexed { index, pin ->
                Feature.fromGeometry(Point.fromLngLat(pin.at.lon, pin.at.lat)).apply {
                    addStringProperty(ID, pin.id)
                    addStringProperty(IMAGE, imageName(pin.text, pin.strong))
                    addNumberProperty(ORDER, index)
                }
            },
        ),
    )
}

private fun imageName(text: String, strong: Boolean) = "pin-$text-$strong"

/** A pill with the price, as on the other maps; MapLibre can only place ready pictures. */
private fun pinPicture(text: String, strong: Boolean, ink: PinInk, density: Float): Bitmap {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 13f * density
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = if (strong) ink.onStrong else ink.text
    }
    val line = density
    val width = paint.measureText(text) + 18 * density
    val height = 26 * density
    val picture = Bitmap.createBitmap(width.toInt(), height.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(picture)
    val box = RectF(line, line, picture.width - line, picture.height - line)
    val shape = Paint(Paint.ANTI_ALIAS_FLAG)
    shape.color = if (strong) ink.strong else ink.paper
    canvas.drawRoundRect(box, height / 2, height / 2, shape)
    shape.style = Paint.Style.STROKE
    shape.strokeWidth = line
    shape.color = if (strong) ink.strong else ink.edge
    canvas.drawRoundRect(box, height / 2, height / 2, shape)
    canvas.drawText(text, 9 * density, height / 2 - (paint.ascent() + paint.descent()) / 2, paint)
    return picture
}

/** For screenshots, which cannot run MapLibre: the same pins on the built-in shapes. */
@Composable
private fun Preview(pins: List<StayPin>, areas: List<StayArea>, start: List<GeoPoint>, top: Dp, bottom: Dp) {
    val context = LocalContext.current
    val paint = mapPaint(RouteEnd.TO)
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val price = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        if (start.isEmpty()) return@Canvas drawRect(paint.colors.land)
        val frame = MapFrame.fit(start, size, Around.toPx(), 90_000.dp.toPx() / WORLD, top.toPx(), bottom.toPx())
        val shapes = WorldShapes.fine(context)
        drawWorld({ shapes }, { shapes }, frame, emptySet(), paint)
        areas.forEach { drawArea(it, chosen = false, frame, paint) }
        val taken = mutableListOf<Rect>()
        pins.forEach { pin ->
            val text = measurer.measure(
                pin.text,
                price.copy(color = if (pin.strong) colors.onSecondary else colors.onSurface),
            )
            val box = Size(text.size.width + 16.dp.toPx(), text.size.height + 8.dp.toPx())
            val spot = Rect(frame.toScreen(pin.at.onMap(), size) - Offset(box.width / 2, box.height / 2), box)
            if (taken.any { it.overlaps(spot) }) return@forEach
            taken += spot
            drawPill(text, spot, if (pin.strong) paint.accent else colors.surfaceContainerLow, colors.outlineVariant)
        }
    }
}
