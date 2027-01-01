package com.github.ljarka.radarek.feature.alerts

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [alertsScreen] to its NavHost. */
@Serializable
object AlertsRoute

fun NavGraphBuilder.alertsScreen(onBack: () -> Unit, onOpenOffer: (String) -> Unit) {
    composable<AlertsRoute> { AlertsScreen(onBack, onOpenOffer) }
}
