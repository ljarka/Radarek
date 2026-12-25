package com.github.ljarka.radarek.feature.alerts

import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import java.time.Instant
import org.junit.Rule
import org.junit.Test

class AlertsScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val alerts = AlertsUiState.Ready(
        listOf(
            AlertEntry(
                id = 2,
                subjectKey = "FR_POZ_BCN_2027-01-14_2027-01-17",
                type = AlertType.DEAL,
                title = "POZ → BCN za 189 zł",
                message = "czw. 14 sty – ndz. 17 sty · 36% poniżej mediany (295 zł) · reguła: Okazje dokądkolwiek",
                pricePln = 189.0,
                bookingUrl = "https://example.com",
                sentAt = Instant.parse("2026-12-25T07:30:00Z"),
            ),
            AlertEntry(
                id = 1,
                subjectKey = "ryanair",
                type = AlertType.HEALTH,
                title = "Ryanair nie zwraca cen",
                message = "3 sprawdzenia z rzędu bez wyniku. BLOCKED_403: HTTP 403",
                sentAt = Instant.parse("2026-12-24T19:05:00Z"),
                muted = true,
            ),
        ),
    )

    @Test
    fun alerts() = paparazzi.snap { AlertsContent(alerts, true, AlertsActions()) }

    @Test
    fun alertsDark() = paparazzi.snap(dark = true) { AlertsContent(alerts, true, AlertsActions()) }

    @Test
    fun empty() = paparazzi.snap { AlertsContent(AlertsUiState.Ready(emptyList()), false, AlertsActions()) }

    @Test
    fun emptyDark() = paparazzi.snap(dark = true) {
        AlertsContent(AlertsUiState.Ready(emptyList()), false, AlertsActions())
    }
}
