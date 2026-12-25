package com.github.ljarka.radarek.core.ui.map

import android.content.Context
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.coalesce
import org.maplibre.android.style.expressions.Expression.eq
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.interpolate
import org.maplibre.android.style.expressions.Expression.linear
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.switchCase
import org.maplibre.android.style.expressions.Expression.zoom
import org.maplibre.android.style.layers.BackgroundLayer
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.FillLayer
import org.maplibre.android.style.layers.Layer
import org.maplibre.android.style.layers.LineLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.backgroundColor
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.fillColor
import org.maplibre.android.style.layers.PropertyFactory.fillOpacity
import org.maplibre.android.style.layers.PropertyFactory.lineColor
import org.maplibre.android.style.layers.PropertyFactory.lineWidth
import org.maplibre.android.style.layers.PropertyFactory.symbolSortKey
import org.maplibre.android.style.layers.PropertyFactory.textAnchor
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.PropertyFactory.visibility
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Feature
import org.maplibre.geojson.FeatureCollection
import org.maplibre.geojson.Point
import org.maplibre.geojson.Polygon

private const val LAND = "radarek-land"
private const val AREAS = "radarek-areas"
private const val AREA_BORDERS = "radarek-area-borders"
private const val AIRPORTS = "radarek-airports"
private const val AIRPORT_NAMES = "radarek-airport-names"
private const val LABELS = "radarek-labels"
private const val NAME = "name"
private const val CHOSEN = "chosen"
private const val AREA_OPACITY = 0.55f
private val Font = arrayOf("Noto Sans Regular")

/** Radarek's own layers on a loaded [style]. With [offline] the built-in land is drawn under them. */
internal class MapLayers(private val style: Style, context: Context, ink: MapInk, offline: Boolean) {
    private val shapes = WorldShapes.fine(context)

    init {
        // Before the first label, so that the names of places stay readable on a chosen country.
        val firstName = style.layers.firstOrNull { it is SymbolLayer }?.id
        fun add(layer: Layer) = if (firstName == null) style.addLayer(layer) else style.addLayerBelow(layer, firstName)
        if (offline) {
            style.addSource(GeoJsonSource(LAND, features(shapes.lands)))
            style.addLayer(BackgroundLayer("$LAND-sea").withProperties(backgroundColor(ink.sea)))
            style.addLayer(FillLayer(LAND, LAND).withProperties(fillColor(ink.land)))
            style.addLayer(LineLayer("$LAND-borders", LAND).withProperties(lineColor(ink.border), lineWidth(0.7f)))
        }
        style.addSource(GeoJsonSource(AREAS))
        style.addSource(GeoJsonSource(AIRPORTS))
        style.addSource(GeoJsonSource(LABELS))
        add(FillLayer(AREAS, AREAS).withProperties(fillOpacity(AREA_OPACITY)))
        add(LineLayer(AREA_BORDERS, AREAS).withProperties(lineWidth(1.2f)))
        named("place", "water_name").forEach {
            it.setProperties(textField(coalesce(get("name:pl"), get("name:latin"), get(NAME))))
        }
        style.addLayer(
            CircleLayer(AIRPORTS, AIRPORTS).withProperties(
                circleRadius(interpolate(linear(), zoom(), stop(2, 2.5f), stop(5, 5.5f), stop(8, 8f))),
                circleStrokeWidth(interpolate(linear(), zoom(), stop(2, 1f), stop(5, 2f))),
            ),
        )
        style.addLayer(
            SymbolLayer(AIRPORT_NAMES, AIRPORTS).withProperties(
                textField(get(NAME)),
                textFont(Font),
                textSize(13f),
                textAnchor(Property.TEXT_ANCHOR_LEFT),
                textOffset(arrayOf(0.8f, 0f)),
                textHaloWidth(1.5f),
                // Where names do not fit side by side, the chosen airports keep theirs.
                symbolSortKey(switchCase(isChosen, literal(0), literal(1))),
            ),
        )
        style.addLayer(
            SymbolLayer(LABELS, LABELS).withProperties(
                textField(get(NAME)),
                textFont(Font),
                textSize(14f),
                textHaloWidth(1.5f),
            ),
        )
    }

    fun show(shown: MapShown, ink: MapInk) {
        if (!style.isFullyLoaded) return
        source(AREAS)?.setGeoJson(features(shapes.lands.filter { it.zone in shown.zones }))
        source(AIRPORTS)?.setGeoJson(
            FeatureCollection.fromFeatures(
                shown.airports.map { airport ->
                    Feature.fromGeometry(Point.fromLngLat(airport.at.lon, airport.at.lat)).apply {
                        addStringProperty(NAME, airport.name)
                        addBooleanProperty(CHOSEN, airport.chosen)
                    }
                },
            ),
        )
        source(LABELS)?.setGeoJson(
            FeatureCollection.fromFeatures(
                shown.labels.map { label ->
                    Feature.fromGeometry(Point.fromLngLat(label.at.lon, label.at.lat))
                        .apply { addStringProperty(NAME, label.text) }
                },
            ),
        )
        style.getLayer(AREAS)?.setProperties(fillColor(ink.area))
        style.getLayer(AREA_BORDERS)?.setProperties(lineColor(ink.accent))
        style.getLayer(AIRPORTS)?.setProperties(
            circleColor(switchCase(isChosen, color(ink.accent), color(ink.point))),
            circleStrokeColor(switchCase(isChosen, color(ink.point), color(ink.accent))),
        )
        named("place").forEach { layer ->
            val isCountry = "country" in layer.id
            val stays = when (shown.names) {
                MapNames.ALL -> "state" !in layer.id

                // provinces crowd out countries and cities
                MapNames.COUNTRIES -> isCountry

                MapNames.NONE -> false
            }
            layer.setProperties(visibility(if (stays) Property.VISIBLE else Property.NONE))
            // The dark style writes countries almost in the color of the land.
            if (isCountry) layer.setProperties(textColor(ink.text), textHaloColor(ink.halo))
        }
        listOf(AIRPORT_NAMES, LABELS).forEach {
            style.getLayer(it)?.setProperties(textColor(ink.text), textHaloColor(ink.halo))
        }
    }

    private fun named(vararg kinds: String) =
        style.layers.filterIsInstance<SymbolLayer>().filter { it.sourceLayer in kinds }

    private fun source(id: String) = style.getSourceAs<GeoJsonSource>(id)

    private fun color(argb: Int) = org.maplibre.android.style.expressions.Expression.color(argb)

    private val isChosen get() = eq(get(CHOSEN), literal(true))

    private fun features(lands: List<Land>) = FeatureCollection.fromFeatures(
        lands.map { land ->
            Feature.fromGeometry(
                Polygon.fromLngLats(land.degrees().map { ring -> ring.map { Point.fromLngLat(it.lon, it.lat) } }),
            )
        },
    )
}
