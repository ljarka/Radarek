package com.github.ljarka.radarek.feature.search

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [homeScreen] to its NavHost. */
@Serializable
object HomeRoute

fun NavGraphBuilder.homeScreen(links: HomeLinks, watched: @Composable () -> Unit) {
    composable<HomeRoute> { HomeScreen(links, watched) }
}
