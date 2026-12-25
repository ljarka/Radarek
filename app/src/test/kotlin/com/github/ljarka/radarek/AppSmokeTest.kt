package com.github.ljarka.radarek

import android.content.Intent
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.github.ljarka.radarek.core.data.AppLinks
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The real app with its real Hilt graph, database and navigation, walked through on test data. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp-xhdpi")
class AppSmokeTest {
    @get:Rule
    val screen = createAndroidComposeRule<MainActivity>()

    private fun waitFor(text: String) = screen.waitUntilAtLeastOneExists(hasText(text, substring = true), 15_000)

    @Test
    fun searchStarOpenAndWriteAnIdea() {
        waitFor("Szukaj lotów")
        screen.onNodeWithText("Ustawienia").performClick()
        waitFor("Źródła cen w telefonie")
        screen.onNodeWithText("Dane testowe").performScrollTo().performClick()
        waitFor("te ceny są wymyślone")

        screen.onNodeWithText("Szukaj").performClick()
        screen.onNodeWithText("Szukaj lotów").performClick()
        waitFor("Znaleziono")
        val star = hasContentDescription("Dodaj do ulubionych")
        screen.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(star)
        screen.onAllNodes(star).onFirst().performClick()

        screen.onNodeWithText("Zapisane").performClick()
        waitFor("Do rozważenia")
        screen.onNodeWithText("Szczegóły").performClick()
        waitFor("Czy to dobra cena?")
        waitFor("Źródło: dane testowe")

        screen.activityRule.scenario.onActivity {
            // What Android does when a notification is tapped while the app is open.
            InstrumentationRegistry.getInstrumentation()
                .callActivityOnNewIntent(it, Intent().putExtra(AppLinks.OPEN_SETTINGS, true))
        }
        waitFor("Pomysły na aplikację")
        screen.onNodeWithText("Otwórz listę pomysłów").performScrollTo().performClick()
        screen.waitUntilDoesNotExist(hasText("Otwórz listę pomysłów"), 15_000)
        screen.onNode(hasSetTextAction()).performTextInput("Mapa z cenami")
        screen.onNodeWithText("Dodaj do listy").performClick()
        waitFor("czeka na wysłanie")
        screen.onAllNodesWithText("Mapa z cenami").onFirst().assertExists()
    }
}
