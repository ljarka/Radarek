package com.github.ljarka.radarek.core.ui.map

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Taps and fingers on the map of regions. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PolandMapTest {
    @get:Rule
    val compose = createComposeRule()

    private val areas by lazy { StayAreas.of(RuntimeEnvironment.getApplication()) }
    private val regions by lazy { areas.of(StayAreaKind.REGION) }
    private var area: String? = null
    private var point: GeoPoint? = null

    private fun show(startAt: GeoPoint? = null) = compose.setContent {
        PolandMap(
            regions,
            "",
            Modifier.size(300.dp).testTag("map"),
            zoomable = true,
            startAt = startAt,
            onTapAt = { point = it },
        ) { area = it.id }
    }

    private fun touch(action: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("map").performTouchInput(action)
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
    }

    private fun tapMiddle(): GeoPoint {
        touch { click(center) }
        return checkNotNull(point)
    }

    @Test
    fun startsWhereTheSmallMapWasTapped() {
        show(checkNotNull(areas["tatry"]).middle)
        tapMiddle()
        assertEquals("tatry", area)
    }

    @Test
    fun fingersBringTheMapCloser() {
        show()
        val middle = tapMiddle()
        touch { click(Offset(width * 0.75f, height / 2f)) }
        val before = checkNotNull(point).lon - middle.lon
        touch {
            pinch(
                center - Offset(20f, 0f),
                center - Offset(80f, 0f),
                center + Offset(20f, 0f),
                center + Offset(80f, 0f),
            )
        }
        assertEquals("what is between the fingers stays", middle.lon, tapMiddle().lon, 0.2)
        touch { click(Offset(width * 0.75f, height / 2f)) }
        val after = checkNotNull(point).lon - middle.lon
        assertTrue("$after of $before", after < before * 0.6)
        touch { doubleClick(center) }
        touch { click(Offset(width * 0.75f, height / 2f)) }
        assertTrue(checkNotNull(point).lon - middle.lon < after * 0.7)
    }

    @Test
    fun theCountryCannotBeLost() {
        show()
        repeat(4) { touch { doubleClick(center) } }
        repeat(8) {
            touch {
                down(Offset(10f, height / 2f))
                repeat(5) { moveBy(Offset(width / 6f, 0f)) }
                up()
            }
        }
        assertTrue("${tapMiddle()}", tapMiddle().lon > 14)
    }

    @Test
    fun everyCityIsInOneRegion() {
        areas.of(StayAreaKind.CITY).forEach { city ->
            assertEquals(city.id, 1, regions.count { city.middle.onMap() in it.land })
        }
    }
}
