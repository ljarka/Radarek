package com.github.ljarka.radarek.feature.search

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: `:app` adds [searchScreen] to its NavHost. */
@Serializable
object SearchRoute

fun NavGraphBuilder.searchScreen(onOpenOffer: (String) -> Unit, onEditRule: (Long) -> Unit) {
    composable<SearchRoute> { SearchScreen(onOpenOffer, onEditRule) }
}
