package com.github.ljarka.radarek.core.testing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import com.github.ljarka.radarek.core.ui.theme.AppTheme
import java.util.Locale
import java.util.TimeZone

/** Tall enough to show a whole scrolling screen in one snapshot. */
val TallScreen: DeviceConfig = DeviceConfig.PIXEL_6.copy(screenHeight = 4_200)

/**
 * The one way to create a Paparazzi rule in this project: same device, same tolerance everywhere.
 *
 * ```
 * @get:Rule val paparazzi = appPaparazzi()
 * @Test fun empty() = paparazzi.snap { HomeContent(...) }
 * @Test fun emptyDark() = paparazzi.snap(dark = true) { HomeContent(...) }
 * ```
 */
fun appPaparazzi(device: DeviceConfig = DeviceConfig.PIXEL_6): Paparazzi =
    Paparazzi(deviceConfig = device.copy(locale = "pl"), maxPercentDifference = 0.1)

/**
 * Snapshot [content] in [AppTheme] under a fixed runtime: explicit night mode, English locale, UTC,
 * no dynamic color. Pass fixed times/data to the composable; never read the clock in a snapshot.
 */
fun Paparazzi.snap(
    dark: Boolean = false,
    device: DeviceConfig = DeviceConfig.PIXEL_6,
    content: @Composable () -> Unit,
) {
    val previousLocale = Locale.getDefault()
    val previousZone = TimeZone.getDefault()
    Locale.setDefault(Locale.ENGLISH)
    TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
    unsafeUpdateConfig(device.copy(locale = "pl", nightMode = if (dark) NightMode.NIGHT else NightMode.NOTNIGHT))
    try {
        snapshot {
            // Tells a component that needs a real device, like the big map, to draw its preview.
            CompositionLocalProvider(LocalInspectionMode provides true) {
                AppTheme(darkTheme = dark, dynamicColor = false) { content() }
            }
        }
    } finally {
        Locale.setDefault(previousLocale)
        TimeZone.setDefault(previousZone)
    }
}
