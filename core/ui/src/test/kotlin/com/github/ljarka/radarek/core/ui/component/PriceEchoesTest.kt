package com.github.ljarka.radarek.core.ui.component

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriceEchoesTest {
    @Test
    fun lateAnswersDoNotOverwriteTyping() {
        val field = PriceEchoes(200.0)
        field.sent(20.0)
        assertFalse(field.isFromOutside(200.0, typed = 20.0))
        field.sent(205.0)
        assertFalse(field.isFromOutside(20.0, typed = 205.0))
        assertFalse(field.isFromOutside(205.0, typed = 205.0))
    }

    @Test
    fun clearedFieldStaysEmptyWhenZeroIsStored() {
        val field = PriceEchoes(200.0)
        field.sent(null)
        assertFalse(field.isFromOutside(0.0, typed = null))
    }

    @Test
    fun presetReplacesTheText() {
        val field = PriceEchoes(null)
        assertTrue(field.isFromOutside(150.0, typed = null))
    }
}
