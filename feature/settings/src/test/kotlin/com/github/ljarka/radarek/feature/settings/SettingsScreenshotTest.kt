package com.github.ljarka.radarek.feature.settings

import com.github.ljarka.radarek.core.data.AppSettings
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.sources.ServerHealth
import com.github.ljarka.radarek.core.sources.ServerSource
import com.github.ljarka.radarek.core.testing.TallScreen
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val state = SettingsUiState(
        settings = AppSettings(
            serverUrl = "http://192.168.1.20:8787",
            serverToken = "key",
            dataMode = DataMode.SELF_HOSTED,
        ),
        sources = listOf(
            SourceRow(
                SourceInfo("ryanair", "Ryanair", SourceTrust.EXPERIMENTAL),
                enabled = true,
                lastRun = SourceRun(
                    "ryanair",
                    RunStatus.OK,
                    42,
                    ranAt = Instant.parse("2026-12-25T12:00:00Z"),
                    durationMs = 5400,
                ),
            ),
            SourceRow(SourceInfo("wizzair", "Wizz Air", SourceTrust.DEEP_LINK_ONLY), enabled = true, lastRun = null),
        ),
        serverCheck = ServerCheck.Connected(
            ServerHealth(
                "0.5.2",
                listOf(
                    ServerSource("ryanair", "Ryanair", "EXPERIMENTAL", true, RunStatus.OK),
                    ServerSource("aviasales", "Aviasales", "EXPERIMENTAL", true, RunStatus.RATE_LIMITED_429),
                    ServerSource("ignav", "Ignav", "EXPERIMENTAL", false),
                    ServerSource("wizzair", "Wizz Air", "EXPERIMENTAL", false),
                ),
            ),
        ),
        backupResult = BackupResult.Imported(3),
        version = "0.1.0",
    )

    @Test
    fun settings() = paparazzi.snap(device = TallScreen) { SettingsContent(state, true, SettingsActions()) }

    @Test
    fun settingsDark() =
        paparazzi.snap(dark = true, device = TallScreen) { SettingsContent(state, false, SettingsActions()) }

    @Test
    fun wrongKey() = paparazzi.snap(device = TallScreen) {
        val refused = ServerCheck.Failed(BrokenConnection(ConnectionProblem.SERVER_REFUSES_KEY))
        SettingsContent(state.copy(serverCheck = refused), true, SettingsActions())
    }

    /** The phone asks the airlines itself, so its own sources are shown. */
    @Test
    fun withoutServer() = paparazzi.snap(device = TallScreen) {
        val alone = state.settings.copy(serverUrl = "", serverToken = "", dataMode = DataMode.ON_DEVICE)
        SettingsContent(state.copy(settings = alone, serverCheck = null), true, SettingsActions())
    }

    @Test
    fun keyIsSafeOnlyAtHomeOrEncrypted() {
        listOf(
            "https://radarek.example.com",
            "http://192.168.1.20:8787",
            "10.0.0.5:8787",
            "100.101.2.3:8787",
            "http://pc.local",
            "",
        )
            .forEach { assertFalse(it, sendsKeyInTheOpen(it)) }
        listOf("http://203.0.113.9:8787", "203.0.113.9", "http://radarek.example.com", "172.32.0.1")
            .forEach { assertTrue(it, sendsKeyInTheOpen(it)) }
    }
}
