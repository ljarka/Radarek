package com.github.ljarka.radarek.core.ui.map

import android.content.Context
import android.graphics.PointF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.ui.component.LocalOnline
import com.github.ljarka.radarek.core.ui.component.RouteEnd
import kotlin.math.hypot
import kotlin.math.pow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.module.http.HttpRequestUtil

internal const val LIGHT_STYLE = "https://tiles.openfreemap.org/styles/positron"
internal const val DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"
private const val RETRY_STYLE_MS = 60_000L
private const val MOVE_MS = 400
private const val CLOSEST = 11.0

internal const val EDGE_DP = 1.2f
internal const val CHOSEN_EDGE_DP = 2.6f

/** A single airport is shown with the country around it, not with its runways. */
private const val START_CLOSEST = 7.0
private val Around = 48.dp
private val Finger = 24.dp

/** An airport to tap, or already [chosen]. */
internal data class MapAirport(val code: String, val name: String, val at: GeoPoint, val chosen: Boolean)

/** A name of a region or continent. */
internal data class MapLabel(val text: String, val at: GeoPoint)

internal enum class MapNames { ALL, COUNTRIES, NONE }

/** What Radarek draws over the streets and cities. */
internal data class MapShown(
    /** Says which borders are drawn. */
    val level: MapLevel,
    val zones: Set<String> = emptySet(),
    val airports: List<MapAirport> = emptyList(),
    val labels: List<MapLabel> = emptyList(),
    /** Names already on the map that stay: ours would only repeat them. */
    val names: MapNames = MapNames.ALL,
    /** Which end of the trip is chosen: gives the color. */
    val end: RouteEnd = RouteEnd.FROM,
)

/** Colors of what is drawn over the map, as MapLibre wants them. */
internal data class MapInk(
    val accent: Int,
    val area: Int,
    val point: Int,
    val text: Int,
    val halo: Int,
    val sea: Int,
    val land: Int,
    val noFlights: Int,
    val edge: Int,
)

/** Lets buttons beside the map move it, and says what it shows. */
@Stable
internal class MapMoves {
    var map: MapLibreMap? = null

    /** The tiles could not be fetched, so the built-in shapes are the map. */
    var simplified by mutableStateOf(false)

    fun zoomIn() = move(CameraUpdateFactory.zoomIn())

    fun zoomOut() = move(CameraUpdateFactory.zoomOut())

    fun wholeWorld() = move(CameraUpdateFactory.newLatLngZoom(LatLng(20.0, 15.0), 0.0))

    private fun move(update: CameraUpdate) {
        map?.animateCamera(update, MOVE_MS)
    }
}

/**
 * The full-screen map: MapLibre with OpenFreeMap tiles, as in Picfort (ADR 0008). The tile server sees which
 * area is viewed; what is chosen is drawn on the phone. Without internet the built-in shapes are the map.
 * [onTap] gets the place in map units and how many of them a finger covers.
 */
@Composable
internal fun BigMap(
    shown: MapShown,
    start: List<GeoPoint>,
    moves: MapMoves,
    onTap: (Offset, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalInspectionMode.current) {
        MapPreview(shown, start, modifier)
    } else {
        LiveMap(shown, start, moves, onTap, modifier)
    }
}

@Composable
private fun mapInk(end: RouteEnd): MapInk {
    val paint = mapPaint(end)
    return MapInk(
        accent = paint.accent.toArgb(),
        area = paint.chosenLand.toArgb(),
        point = paint.ring.toArgb(),
        text = MaterialTheme.colorScheme.onSurface.toArgb(),
        halo = paint.ring.toArgb(),
        sea = paint.colors.sea.toArgb(),
        land = paint.colors.land.toArgb(),
        noFlights = paint.colors.noFlights.toArgb(),
        edge = paint.edge.toArgb(),
    )
}

@Composable
private fun LiveMap(
    shown: MapShown,
    start: List<GeoPoint>,
    moves: MapMoves,
    onTap: (Offset, Float) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val ink = mapInk(shown.end)
    val dark = Color(ink.point).luminance() < 0.5f
    val density = context.resources.displayMetrics.density
    val currentOnTap by rememberUpdatedState(onTap)
    var map by remember { mutableStateOf<MapLibreMap?>(null) }
    var layers by remember { mutableStateOf<MapLayers?>(null) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }
    // Halves of a zoom level: clusters change while zooming, but not with every frame.
    var zoomStep by remember { mutableIntStateOf(0) }
    val clusters = remember(shown.airports, zoomStep) { shown.airports.clustered(dpPerUnit(zoomStep / 2.0)) }
    val currentClusters by rememberUpdatedState(if (shown.level == MapLevel.AIRPORT) clusters else emptyList())
    val view = remember {
        mapView(context).apply {
            addOnDidFailLoadingMapListener { failed = true }
            getMapAsync { ready ->
                ready.setMaxZoomPreference(CLOSEST)
                ready.addOnMapClickListener { at ->
                    val here = ready.projection.toScreenLocation(at)
                    val cluster = currentClusters.filter { it.airports.size > 1 }.firstOrNull {
                        val middle = ready.projection.toScreenLocation(LatLng(it.at.lat, it.at.lon))
                        hypot(middle.x - here.x, middle.y - here.y) <= Finger.value * density
                    }
                    if (cluster != null) {
                        val points = cluster.airports.map { it.at }
                        ready.animateCamera(cameraFor(points, (Around.value * density).toInt(), ready), MOVE_MS)
                        return@addOnMapClickListener true
                    }
                    val beside = ready.projection.fromScreenLocation(PointF(here.x + Finger.value * density, here.y))
                    currentOnTap(
                        Offset(mapX(at.longitude), mapY(at.latitude)),
                        mapX(beside.longitude) - mapX(at.longitude),
                    )
                    true
                }
                ready.addOnCameraMoveListener { zoomStep = (ready.cameraPosition.zoom * 2).toInt() }
                map = ready
                moves.map = ready
            }
        }
    }
    FollowLifecycle(lifecycle, view) { moves.map = null }

    LaunchedEffect(map, dark, attempt) {
        val ready = map ?: return@LaunchedEffect
        layers = null
        failed = false
        ready.setStyle(if (dark) DARK_STYLE else LIGHT_STYLE) { layers = MapLayers(it, context, ink, offline = false) }
    }
    LaunchedEffect(map, failed) {
        if (!failed) return@LaunchedEffect
        if (layers == null) map?.setStyle(emptyStyle()) { layers = MapLayers(it, context, ink, offline = true) }
        delay(RETRY_STYLE_MS)
        attempt++
    }
    val online = LocalOnline.current
    LaunchedEffect(online) { if (online && failed) attempt++ }
    LaunchedEffect(failed) { moves.simplified = failed }
    LaunchedEffect(layers, shown, clusters, ink) {
        withContext(Dispatchers.Default) { WorldShapes.fine(context).borders }
        layers?.show(shown, clusters, ink)
    }
    LaunchedEffect(map) {
        map?.let {
            view.post {
                it.moveCamera(cameraFor(start, (Around.value * density).toInt(), it))
                zoomStep = (it.cameraPosition.zoom * 2).toInt()
            }
        }
    }

    AndroidView(factory = { view }, modifier = modifier)
}

/** MapLibre shows the world on 512 dp at zoom 0, twice as wide with every level. */
private fun dpPerUnit(zoom: Double): Float = (512 * 2.0.pow(zoom) / WORLD).toFloat()

internal fun mapView(context: Context): MapView {
    MapLibre.getInstance(context)
    HttpRequestUtil.setLogEnabled(false) // tile addresses tell what is looked at
    val options = MapLibreMapOptions.createFromAttributes(context)
        .textureMode(true) // moves and clips with the Compose screen around it
        .compassEnabled(false)
        .rotateGesturesEnabled(false)
        .tiltGesturesEnabled(false)
        // The attribution is a text on the screen instead.
        .attributionEnabled(false)
        .logoEnabled(false)
    return MapView(context, options).apply { onCreate(null) }
}

private fun cameraFor(points: List<GeoPoint>, padding: Int, map: MapLibreMap): CameraUpdate {
    val places = points.map { LatLng(it.lat, it.lon) }
    if (places.size == 1) return CameraUpdateFactory.newLatLngZoom(places.single(), START_CLOSEST)
    val bounds = LatLngBounds.Builder().includes(places).build()
    val camera = map.getCameraForLatLngBounds(bounds, intArrayOf(padding, padding, padding, padding))
        ?: return CameraUpdateFactory.newLatLngBounds(bounds, padding)
    return CameraUpdateFactory.newLatLngZoom(camera.target ?: bounds.center, minOf(camera.zoom, START_CLOSEST))
}

internal fun emptyStyle() = Style.Builder().fromJson("""{"version":8,"sources":{},"layers":[]}""")

@Composable
internal fun FollowLifecycle(lifecycle: Lifecycle, view: MapView, onGone: () -> Unit) {
    DisposableEffect(lifecycle, view) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            onGone()
            // Closing the map comes before the lifecycle's own events.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }
}

/** For previews and screenshots, which cannot run MapLibre: the same content on the built-in shapes. */
@Composable
private fun MapPreview(shown: MapShown, start: List<GeoPoint>, modifier: Modifier) {
    val context = LocalContext.current
    val paint = mapPaint(shown.end)
    val texts = rememberTextMeasurer()
    val names = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurface)
    Canvas(modifier.fillMaxSize().clipToBounds()) {
        val view = MapFrame.fit(start, size, Around.toPx(), Float.MAX_VALUE)
        val shapes = WorldShapes.fine(context)
        drawRect(paint.colors.sea)
        val origin = view.toScreen(Offset.Zero, size)
        withTransform({
            translate(origin.x, origin.y)
            scale(view.scale, view.scale, Offset.Zero)
        }) {
            shapes.lands.forEach { land ->
                val color = when (land.zone) {
                    null -> paint.colors.noFlights
                    in shown.zones -> paint.chosenLand
                    else -> paint.colors.land
                }
                drawPath(land.path, color)
            }

            fun draw(borders: List<Border>, color: Color, width: Float) = borders.forEach { border ->
                val path = Path().apply {
                    border.line.forEachIndexed { i, at -> if (i == 0) moveTo(at.x, at.y) else lineTo(at.x, at.y) }
                }
                drawPath(path, color, style = Stroke(width.dp.toPx() / view.scale, join = StrokeJoin.Round))
            }
            draw(shapes.borders.around(shown.level), paint.edge, EDGE_DP)
            draw(shapes.borders.aroundChosen(shown.level, shown.zones), paint.accent, CHOSEN_EDGE_DP)
        }
        shown.airports.clustered(view.scale / density).forEach { cluster ->
            val at = view.toScreen(cluster.at.onMap(), size)
            val single = cluster.airports.singleOrNull()
            if (single != null) {
                drawAirport(at, single.chosen, 5.dp, paint)
            } else {
                drawAirport(at, cluster.chosen > 0, 13.dp, paint)
                val color = if (cluster.chosen > 0) paint.ring else names.color
                val text = texts.measure(cluster.text, names.copy(color = color))
                drawText(text, topLeft = at - Offset(text.size.width / 2f, text.size.height / 2f))
            }
        }
    }
}
