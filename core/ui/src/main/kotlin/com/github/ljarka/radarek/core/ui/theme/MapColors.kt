package com.github.ljarka.radarek.core.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Colors of the map that Material has no names for. Points and borders of a choice use the color scheme. */
@Immutable
data class MapColors(
    val sea: Color,
    val land: Color,
    /** Land with no airport to choose. */
    val otherLand: Color,
    val border: Color,
    val chosenFrom: Color,
    val chosenTo: Color,
)

internal val LightMapColors = MapColors(
    sea = MapSeaLight,
    land = BrandContainerLowestLight,
    otherLand = MapOtherLandLight,
    border = MapBorderLight,
    chosenFrom = MapChosenFromLight,
    chosenTo = MapChosenToLight,
)

internal val DarkMapColors = MapColors(
    sea = BrandContainerLowestDark,
    land = BrandContainerHighDark,
    otherLand = MapOtherLandDark,
    border = MapBorderDark,
    chosenFrom = BrandPrimaryContainerDark,
    chosenTo = BrandSecondaryContainerDark,
)

val LocalMapColors = staticCompositionLocalOf { LightMapColors }
