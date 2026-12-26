package com.github.ljarka.radarek.core.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.ui.component.SteadyRangeSlider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A finger rarely moves straight: here it goes up first and only then along the slider. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SteadySlidersTest {
    @get:Rule
    val compose = createComposeRule()

    private val scroll = ScrollState(0)
    private var value by mutableStateOf(0f..10f)

    private fun show() {
        compose.setContent {
            Column(Modifier.size(300.dp).verticalScroll(scroll)) {
                Spacer(Modifier.height(200.dp))
                SteadyRangeSlider(value, { value = it }, 0f..20f, Modifier.testTag("slider"))
                Spacer(Modifier.height(900.dp))
            }
        }
    }

    private fun drag(fromShare: Float) {
        show()
        // Each step apart, as on a phone, where the screen is drawn between them.
        touch { down(Offset(width * fromShare, height / 2f)) }
        repeat(5) { touch { moveBy(Offset(4f, -12f)) } }
        repeat(5) { touch { moveBy(Offset(16f, -4f)) } }
        touch { up() }
    }

    private fun touch(action: TouchInjectionScope.() -> Unit) {
        compose.onNodeWithTag("slider").performTouchInput(action)
        compose.waitForIdle()
    }

    @Test
    fun theThumbMovesAndThePageStays() {
        drag(fromShare = 0.5f)
        assertEquals(0, scroll.value)
        assertTrue("$value", value.endInclusive > 12f)
    }

    @Test
    fun aSwipeBesideTheThumbsScrolls() {
        drag(fromShare = 0.75f)
        assertTrue(scroll.value > 0)
        assertEquals(0f..10f, value)
    }

    @Test
    fun aTapAndAMoveToTheSideBringTheNearestThumb() {
        show()
        touch { click(Offset(width * 0.75f, height / 2f)) }
        assertEquals(15f, value.endInclusive, 0.2f)
        touch { swipe(Offset(width * 0.25f, height / 2f), Offset(width * 0.4f, height / 2f)) }
        assertEquals(8f, value.start, 0.2f)
        assertEquals(15f, value.endInclusive, 0.2f)
    }

    @Test
    fun thumbsInOnePlaceCanBePulledApart() {
        value = 10f..10f
        show()
        touch { swipe(center, Offset(width * 0.25f, height / 2f)) }
        assertEquals(5f, value.start, 0.2f)
        assertEquals(10f, value.endInclusive, 0.2f)
    }
}
