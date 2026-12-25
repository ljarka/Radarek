package com.github.ljarka.radarek

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.github.ljarka.radarek.feature.alerts.AlertsRoute
import com.github.ljarka.radarek.feature.alerts.alertsScreen
import com.github.ljarka.radarek.feature.details.OfferDetailsRoute
import com.github.ljarka.radarek.feature.details.RuleDetailsRoute
import com.github.ljarka.radarek.feature.details.RuleEditorRoute
import com.github.ljarka.radarek.feature.details.RuleEditorViewModel
import com.github.ljarka.radarek.feature.details.detailsScreens
import com.github.ljarka.radarek.feature.ideas.IdeasRoute
import com.github.ljarka.radarek.feature.ideas.ideasScreen
import com.github.ljarka.radarek.feature.saved.SavedRoute
import com.github.ljarka.radarek.feature.saved.savedScreen
import com.github.ljarka.radarek.feature.search.SearchRoute
import com.github.ljarka.radarek.feature.search.searchScreen
import com.github.ljarka.radarek.feature.settings.SettingsRoute
import com.github.ljarka.radarek.feature.settings.settingsScreen

/** Where a notification leads. */
sealed interface Requested {
    data class Offer(val offerKey: String) : Requested

    data object Settings : Requested
}

private enum class TopLevel(val route: Any, val label: Int, val icon: ImageVector) {
    SEARCH(SearchRoute, R.string.tab_search, Icons.Filled.Search),
    SAVED(SavedRoute, R.string.tab_saved, Icons.Filled.Star),
    ALERTS(AlertsRoute, R.string.tab_alerts, Icons.Filled.Notifications),
    SETTINGS(SettingsRoute, R.string.tab_settings, Icons.Filled.Settings),
}

/** The app: four tabs with a bottom bar, details on top of them without it. */
@Composable
fun AppShell(request: Requested?, onRequestDone: () -> Unit) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val current = TopLevel.entries.find { entry?.destination?.hasRoute(it.route::class) == true }
    LaunchedEffect(request) {
        when (request) {
            null -> return@LaunchedEffect
            is Requested.Offer -> navController.navigate(OfferDetailsRoute(request.offerKey))
            Requested.Settings -> navController.openTab(TopLevel.SETTINGS)
        }
        onRequestDone()
    }
    Scaffold(
        contentWindowInsets = if (current == null) WindowInsets() else ScaffoldDefaults.contentWindowInsets,
        bottomBar = {
            if (current != null) {
                NavigationBar {
                    TopLevel.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = tab == current,
                            onClick = { navController.openTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(stringResource(tab.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Screens draw their own top bar under the status bar, so only the bottom is used here.
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        AppNavHost(navController, Modifier.padding(bottom).consumeWindowInsets(bottom))
    }
}

/**
 * Root navigation graph: the only place that knows every feature. Navigation between features
 * happens here through the callbacks their `NavGraphBuilder` extensions take.
 */
@Composable
private fun AppNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    val openOffer: (String) -> Unit = { navController.navigate(OfferDetailsRoute(it)) }
    val editRule: (Long) -> Unit = { navController.navigate(RuleEditorRoute(it)) }
    val back: () -> Unit = { navController.popBackStack() }
    NavHost(navController = navController, startDestination = SearchRoute, modifier = modifier) {
        searchScreen(openOffer, editRule)
        savedScreen(
            onOpenOffer = openOffer,
            onOpenRule = { navController.navigate(RuleDetailsRoute(it)) },
            onNewRule = { editRule(RuleEditorViewModel.NEW_RULE) },
        )
        alertsScreen(openOffer)
        settingsScreen(onOpenIdeas = { navController.navigate(IdeasRoute) })
        detailsScreens(back, openOffer, editRule)
        ideasScreen(back)
    }
}

private fun NavHostController.openTab(tab: TopLevel) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
