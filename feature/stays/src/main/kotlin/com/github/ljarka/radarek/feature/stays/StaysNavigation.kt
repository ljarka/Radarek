package com.github.ljarka.radarek.feature.stays

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.github.ljarka.radarek.core.model.StayParty
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Navigation contract of this feature: `:app` adds [staysScreens] to its NavHost. */
@Serializable
object StaysRoute

@Serializable
internal data class StayAreaRoute(val area: String)

/** [query] is a [StayQuery] as text. */
@Serializable
internal data class StayResultsRoute(val query: String)

/** [party] is a [StayParty] as JSON. */
@Serializable
internal data class StayPlaceRoute(val id: String, val party: String) {
    constructor(id: String, party: StayParty) : this(id, Json.encodeToString(party))

    fun party(): StayParty = Json.decodeFromString(party)
}

@Serializable
internal object StayAlertsRoute

/** Opens one place, for a tapped notification. */
fun NavController.openStay(id: String, party: StayParty) = navigate(StayPlaceRoute(id, party))

fun NavGraphBuilder.staysScreens(navController: NavController, onOpenSettings: () -> Unit) {
    val openStay: (String, StayParty) -> Unit = navController::openStay
    val openResults: (StayQuery) -> Unit = { navController.navigate(StayResultsRoute(it.toText())) }
    val back: () -> Unit = { navController.popBackStack() }
    composable<StaysRoute> {
        StaysScreen(
            StaysLinks(
                onOpenStay = openStay,
                onOpenArea = { navController.navigate(StayAreaRoute(it)) },
                onSearch = openResults,
                onOpenAlerts = { navController.navigate(StayAlertsRoute) },
                onOpenSettings = onOpenSettings,
            ),
        )
    }
    composable<StayAreaRoute> {
        StayAreaScreen(it.toRoute<StayAreaRoute>().area, back, openStay, openResults, onOpenSettings)
    }
    composable<StayResultsRoute> { StayResultsScreen(back, openStay, onOpenSettings) }
    composable<StayPlaceRoute> { StayPlaceScreen(back, openStay, onOpenSettings) }
    composable<StayAlertsRoute> { StayAlertsScreen(back, openStay) }
}
