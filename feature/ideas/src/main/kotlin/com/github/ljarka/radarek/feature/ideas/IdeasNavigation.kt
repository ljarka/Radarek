package com.github.ljarka.radarek.feature.ideas

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [ideasScreen] to its NavHost. */
@Serializable
object IdeasRoute

fun NavGraphBuilder.ideasScreen(onBack: () -> Unit) {
    composable<IdeasRoute> { IdeasScreen(onBack) }
}
