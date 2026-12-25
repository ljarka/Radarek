package com.github.ljarka.radarek.core.ui.component

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LabelPlacerTest {
    private val area = Size(300f, 200f)
    private val label = Size(80f, 12f)

    @Test
    fun labelMovesAwayFromThePriceLine() {
        val fallsFromTheLeft = LabelPlacer(listOf(Offset(0f, 90f), Offset(90f, 110f), Offset(300f, 20f)), area, 4f)
        val place = fallsFromTheLeft.place(100f, label)
        assertTrue(place.free)
        assertTrue(place.box.left > 150f)
    }

    @Test
    fun labelsOfCloseLinesDoNotOverlap() {
        val placer = LabelPlacer(listOf(Offset(0f, 10f), Offset(300f, 10f)), area, 4f)
        placer.avoid(listOf(100f, 105f))
        val first = placer.place(100f, label)
        val second = placer.place(105f, label)
        assertTrue(first.free && second.free)
        assertFalse(first.box.overlaps(second.box))
    }
}
