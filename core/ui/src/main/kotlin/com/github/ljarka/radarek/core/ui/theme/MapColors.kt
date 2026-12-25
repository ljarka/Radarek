package com.github.ljarka.radarek.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of the map that Material has no names for. Points and lines use the color scheme. */
@Immutable
data class MapColors(
    val sea: Color,
    val land: Color,
    /** Land with no airport to choose. */
    val otherLand: Color,
    /** The same on the map where one chooses: clearly not to be tapped. */
    val noFlights: Color,
    val border: Color,
    val chosen: Color,
)

internal val LightMapColors =
    MapColors(MapSeaLight, MapLandLight, MapOtherLandLight, MapNoFlightsLight, MapBorderLight, MapChosenLight)

internal val DarkMapColors =
    MapColors(MapSeaDark, MapLandDark, MapOtherLandDark, MapNoFlightsDark, MapBorderDark, MapChosenDark)

val LocalMapColors = staticCompositionLocalOf { LightMapColors }

/** The square with the dates of a trip, the warm spot of every card. */
@Immutable
data class TileColors(val background: Color, val ink: Color)

internal val LightTileColors = TileColors(TileLight, OnTileLight)

internal val DarkTileColors = TileColors(TileDark, OnTileDark)

val LocalTileColors = staticCompositionLocalOf { LightTileColors }
