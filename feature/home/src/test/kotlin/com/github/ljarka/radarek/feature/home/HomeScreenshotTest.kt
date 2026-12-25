package com.github.ljarka.radarek.feature.home

import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import org.junit.Rule
import org.junit.Test

/**
 * Screenshots of every distinct state, light and dark. After an intentional UI change:
 * `./gradlew :feature:home:recordPaparazziDebug`, then review the PNGs in src/test/snapshots.
 */
class HomeScreenshotTest {

    @get:Rule
    val paparazzi = appPaparazzi()

    @Test
    fun morning() = paparazzi.snap { HomeContent(HomeUiState(PartOfDay.MORNING)) }

    @Test
    fun eveningDark() = paparazzi.snap(dark = true) { HomeContent(HomeUiState(PartOfDay.EVENING)) }
}
