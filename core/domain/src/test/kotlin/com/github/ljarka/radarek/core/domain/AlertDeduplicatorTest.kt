package com.github.ljarka.radarek.core.domain

import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertDeduplicatorTest {
    private val now = Instant.parse("2026-12-25T12:00:00Z")

    private fun send(price: Double, hoursAgo: Long, muted: Boolean = false) = AlertDeduplicator.shouldSend(
        last = LastAlert(300.0, now - Duration.ofHours(hoursAgo), muted),
        pricePln = price,
        now = now,
        cooldownHours = 48,
    )

    @Test
    fun firstAlertIsAlwaysSent() = assertTrue(AlertDeduplicator.shouldSend(null, 300.0, now, 48))

    @Test
    fun samePriceIsSilentUntilTheCooldownEnds() {
        assertFalse(send(300.0, hoursAgo = 47))
        assertTrue(send(300.0, hoursAgo = 48))
    }

    @Test
    fun furtherTenPercentDropBreaksTheCooldown() {
        assertFalse(send(270.01, hoursAgo = 1))
        assertTrue(send(270.0, hoursAgo = 1))
        assertTrue(send(200.0, hoursAgo = 1))
    }

    @Test
    fun mutedOfferStaysSilent() {
        assertFalse(send(100.0, hoursAgo = 1, muted = true))
        assertFalse(send(100.0, hoursAgo = 1000, muted = true))
    }
}
