package com.github.ljarka.radarek.feature.ideas

import com.github.ljarka.radarek.core.data.IdeaItem
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import java.time.Instant
import org.junit.Rule
import org.junit.Test

class IdeasScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val at = Instant.parse("2026-12-25T12:00:00Z")
    private val state = IdeasUiState(
        ideas = listOf(
            IdeaItem(Idea("1", "Mapa z cenami", createdAt = at), synced = false),
            IdeaItem(Idea("2", "Widżet z najtańszym lotem", IdeaStatus.PLANNED, "W wersji 0.2", at), synced = true),
            IdeaItem(Idea("3", "Loty z Berlina", IdeaStatus.DONE, createdAt = at), synced = true),
        ),
        hasServer = false,
    )

    @Test
    fun ideas() = paparazzi.snap { IdeasContent(state, {}, {}, {}) }

    @Test
    fun ideasDark() = paparazzi.snap(dark = true) { IdeasContent(state, {}, {}, {}) }
}
