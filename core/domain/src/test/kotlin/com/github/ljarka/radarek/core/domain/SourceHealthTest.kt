package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SourceRun
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SourceHealthTest {
    private val now = Instant.parse("2026-12-25T12:00:00Z")

    private fun runs(vararg newestFirst: RunStatus) = newestFirst.map { SourceRun("ryanair", it, ranAt = now) }

    @Test
    fun httpCodesMapToStatuses() {
        assertEquals(RunStatus.OK, SourceHealth.statusForHttp(200))
        assertEquals(RunStatus.BLOCKED_403, SourceHealth.statusForHttp(403))
        assertEquals(RunStatus.RATE_LIMITED_429, SourceHealth.statusForHttp(429))
        assertEquals(RunStatus.NETWORK_ERROR, SourceHealth.statusForHttp(503))
        assertEquals(RunStatus.NETWORK_ERROR, SourceHealth.statusForHttp(404))
    }

    @Test
    fun warnsOnceOnTheThirdBadRun() {
        assertFalse(SourceHealth.shouldWarn(runs(RunStatus.EMPTY, RunStatus.EMPTY)))
        assertTrue(
            SourceHealth.shouldWarn(runs(RunStatus.EMPTY, RunStatus.BLOCKED_403, RunStatus.PARSE_ERROR, RunStatus.OK)),
        )
        assertFalse(SourceHealth.shouldWarn(runs(RunStatus.EMPTY, RunStatus.EMPTY, RunStatus.EMPTY, RunStatus.EMPTY)))
    }

    @Test
    fun aGoodRunEndsTheStreak() {
        assertFalse(SourceHealth.shouldWarn(runs(RunStatus.OK, RunStatus.EMPTY, RunStatus.EMPTY, RunStatus.EMPTY)))
    }

    @Test
    fun refusalsBackOffLongerEachTime() {
        assertNull(SourceHealth.blockedUntil(runs(RunStatus.OK, RunStatus.BLOCKED_403), now))
        assertEquals(now + Duration.ofHours(1), SourceHealth.blockedUntil(runs(RunStatus.RATE_LIMITED_429), now))
        val three = runs(RunStatus.BLOCKED_403, RunStatus.BLOCKED_403, RunStatus.RATE_LIMITED_429, RunStatus.OK)
        assertEquals(now + Duration.ofHours(4), SourceHealth.blockedUntil(three, now))
        assertNull(SourceHealth.blockedUntil(three, now + Duration.ofHours(4)))
        assertEquals(
            now + Duration.ofHours(24),
            SourceHealth.blockedUntil(
                runs(
                    *Array(9) {
                        RunStatus.BLOCKED_403
                    },
                ),
                now,
            ),
        )
    }
}
