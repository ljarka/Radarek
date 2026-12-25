package com.github.ljarka.radarek.core.domain

import java.time.Duration
import java.time.Instant

/** The last alert sent for an offer. */
data class LastAlert(val pricePln: Double, val sentAt: Instant, val muted: Boolean = false)

/** Stops repeated alerts for one offer, unless it gets clearly cheaper again. */
object AlertDeduplicator {
    /** A further drop this big against the last alert is worth another one during the cooldown. */
    const val RENOTIFY_DROP = 0.10

    fun shouldSend(last: LastAlert?, pricePln: Double, now: Instant, cooldownHours: Int): Boolean = when {
        last == null -> true
        last.muted -> false
        Duration.between(last.sentAt, now) >= Duration.ofHours(cooldownHours.toLong()) -> true
        else -> pricePln <= last.pricePln * (1 - RENOTIFY_DROP) + ROUNDING
    }

    private const val ROUNDING = 1e-6
}
