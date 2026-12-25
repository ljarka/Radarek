package com.github.ljarka.radarek.feature.settings

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [settingsScreen] to its NavHost. */
@Serializable
object SettingsRoute

fun NavGraphBuilder.settingsScreen(onOpenIdeas: () -> Unit) {
    composable<SettingsRoute> { SettingsScreen(onOpenIdeas) }
}
