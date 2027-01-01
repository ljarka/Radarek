package com.github.ljarka.radarek

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.github.ljarka.radarek.core.data.StayLink
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.BarItem
import com.github.ljarka.radarek.core.ui.component.FloatingTabBar
import com.github.ljarka.radarek.core.ui.component.FloatingTabBarSpace
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.LocalOnline
import com.github.ljarka.radarek.core.ui.component.OfflineStrip
import com.github.ljarka.radarek.core.ui.component.OfflineStripSpace
import com.github.ljarka.radarek.feature.alerts.AlertsRoute
import com.github.ljarka.radarek.feature.alerts.alertsScreen
import com.github.ljarka.radarek.feature.details.OfferDetailsRoute
import com.github.ljarka.radarek.feature.details.RoutePricesRoute
import com.github.ljarka.radarek.feature.details.RuleDetailsRoute
import com.github.ljarka.radarek.feature.details.RuleEditorRoute
import com.github.ljarka.radarek.feature.details.RuleEditorViewModel
import com.github.ljarka.radarek.feature.details.detailsScreens
import com.github.ljarka.radarek.feature.ideas.IdeasRoute
import com.github.ljarka.radarek.feature.ideas.ideasScreen
import com.github.ljarka.radarek.feature.saved.SavedScreen
import com.github.ljarka.radarek.feature.search.HomeLinks
import com.github.ljarka.radarek.feature.search.HomeRoute
import com.github.ljarka.radarek.feature.search.homeScreen
import com.github.ljarka.radarek.feature.settings.SettingsRoute
import com.github.ljarka.radarek.feature.settings.settingsScreen
import com.github.ljarka.radarek.feature.stays.StaysRoute
import com.github.ljarka.radarek.feature.stays.openStay
import com.github.ljarka.radarek.feature.stays.staysScreens

/** Where a notification leads. */
sealed interface Requested {
    data class Offer(val offerKey: String) : Requested

    data class Stay(val link: StayLink) : Requested

    data object Settings : Requested
}

private enum class TopLevel(val route: Any, val label: Int) {
    FLIGHTS(HomeRoute, R.string.tab_flights),
    STAYS(StaysRoute, R.string.tab_stays),
    SETTINGS(SettingsRoute, R.string.tab_settings),
    ;

    @Composable
    fun icon(): Painter = when (this) {
        FLIGHTS -> painterResource(CoreR.drawable.ic_flight)
        STAYS -> painterResource(CoreR.drawable.ic_bed)
        SETTINGS -> rememberVectorPainter(Icons.Filled.Settings)
    }
}

/** The app: flights, stays and settings with a bar floating over them, details on top without it. */
@Composable
fun AppShell(request: Requested?, online: Boolean, onRequestDone: () -> Unit) {
    val navController = rememberNavController()
    val entry by navController.currentBackStackEntryAsState()
    val current = TopLevel.entries.find { entry?.destination?.hasRoute(it.route::class) == true }
    LaunchedEffect(request) {
        when (request) {
            null -> return@LaunchedEffect
            is Requested.Offer -> navController.navigate(OfferDetailsRoute(request.offerKey))
            is Requested.Stay -> navController.openStay(request.link.id, request.link.party)
            Requested.Settings -> navController.openTab(TopLevel.SETTINGS)
        }
        onRequestDone()
    }
    // On a screen opened from a tab the bar still shows the tab one came from.
    var tab by rememberSaveable { mutableStateOf(TopLevel.FLIGHTS) }
    if (current != null) tab = current
    val withBar = current != null || entry?.destination?.hasRoute(RoutePricesRoute::class) == true
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        val covered = when {
            !withBar -> 0.dp
            online -> FloatingTabBarSpace
            else -> FloatingTabBarSpace + OfflineStripSpace
        }
        CompositionLocalProvider(LocalBottomBarSpace provides covered, LocalOnline provides online) {
            AppNavHost(navController)
        }
        if (withBar) {
            AnimatedVisibility(
                !online,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = FloatingTabBarSpace),
                enter = fadeIn(),
                exit = fadeOut(),
            ) { OfflineStrip() }
            val items = TopLevel.entries.map { BarItem(stringResource(it.label), it.icon()) }
            FloatingTabBar(
                items,
                tab.ordinal,
                { chosen ->
                    // Tapping the tab one is in goes back to its first screen.
                    val start = tab.route
                    tab = TopLevel.entries[chosen]
                    if (tab.route == start) {
                        navController.popBackStack(start, inclusive = false)
                    } else {
                        navController.openTab(tab)
                    }
                },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
            )
        }
    }
}

/**
 * Root navigation graph: the only place that knows every feature. Navigation between features
 * happens here through the callbacks their `NavGraphBuilder` extensions take.
 */
@Composable
private fun AppNavHost(navController: NavHostController) {
    val openRoute: (String, String) -> Unit = { from, to -> navController.navigate(RoutePricesRoute(from, to)) }
    val openOffer: (String) -> Unit = { navController.navigate(OfferDetailsRoute(it)) }
    val editRule: (Long) -> Unit = { navController.navigate(RuleEditorRoute(it)) }
    val openSettings: () -> Unit = { navController.openTab(TopLevel.SETTINGS) }
    val back: () -> Unit = { navController.popBackStack() }
    NavHost(navController = navController, startDestination = HomeRoute) {
        homeScreen(
            HomeLinks(openOffer, openRoute, editRule, openSettings, { navController.navigate(AlertsRoute) }),
            watched = {
                SavedScreen(
                    onOpenOffer = openOffer,
                    onOpenRule = { navController.navigate(RuleDetailsRoute(it)) },
                    onNewRule = { editRule(RuleEditorViewModel.NEW_RULE) },
                )
            },
        )
        alertsScreen(back, openOffer)
        staysScreens(navController, openSettings)
        settingsScreen(onOpenIdeas = { navController.navigate(IdeasRoute) })
        detailsScreens(back, openOffer, openRoute, editRule)
        ideasScreen(back)
    }
}

private fun NavHostController.openTab(tab: TopLevel) = navigate(tab.route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
