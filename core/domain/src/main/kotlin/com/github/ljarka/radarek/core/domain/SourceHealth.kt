package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SourceRun
import java.time.Duration
import java.time.Instant

/** Maps source runs to their health: when to warn the user and when to leave a source alone. */
object SourceHealth {
    /** This many bad runs in a row make a technical alert. */
    const val WARN_AFTER = 3

    private val MIN_BACKOFF = Duration.ofHours(1)
    private val MAX_BACKOFF = Duration.ofHours(24)
    private const val MAX_DOUBLINGS = 5

    fun statusForHttp(code: Int): RunStatus = when (code) {
        in 200..299 -> RunStatus.OK
        403 -> RunStatus.BLOCKED_403
        429 -> RunStatus.RATE_LIMITED_429
        else -> RunStatus.NETWORK_ERROR
    }

    /** Runs without a single offer since the last good one. [newestFirst] holds the runs of one source. */
    fun badRunsInARow(newestFirst: List<SourceRun>): Int = newestFirst.takeWhile { it.status != RunStatus.OK }.size

    /** True for as long as the streak lasts: the caller warns once per streak. */
    fun isBroken(newestFirst: List<SourceRun>): Boolean = badRunsInARow(newestFirst) >= WARN_AFTER

    /**
     * When a source that refused us (403, 429) may be asked again: 1 h after the first refusal,
     * then 2 h, 4 h, up to a day. Null when it may be asked now.
     */
    fun blockedUntil(newestFirst: List<SourceRun>, now: Instant): Instant? {
        val refusals = newestFirst.takeWhile {
            it.status == RunStatus.BLOCKED_403 ||
                it.status == RunStatus.RATE_LIMITED_429
        }
        if (refusals.isEmpty()) return null
        val doublings = (refusals.size - 1).coerceAtMost(MAX_DOUBLINGS)
        val until = refusals.first().ranAt + MIN_BACKOFF.multipliedBy(1L shl doublings).coerceAtMost(MAX_BACKOFF)
        return until.takeIf { it > now }
    }
}
