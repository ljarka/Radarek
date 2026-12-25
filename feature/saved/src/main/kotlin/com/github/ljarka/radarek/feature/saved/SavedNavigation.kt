package com.github.ljarka.radarek.feature.saved

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [savedScreen] to its NavHost. */
@Serializable
object SavedRoute

fun NavGraphBuilder.savedScreen(onOpenOffer: (String) -> Unit, onOpenRule: (Long) -> Unit, onNewRule: () -> Unit) {
    composable<SavedRoute> { SavedScreen(onOpenOffer, onOpenRule, onNewRule) }
}
