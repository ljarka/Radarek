package com.github.ljarka.radarek.feature.details

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

/** Navigation contract of this feature: one flight, one route, one watch rule, and the rule's editor. */
@Serializable
data class OfferDetailsRoute(val offerKey: String)

@Serializable
data class RoutePricesRoute(val origin: String, val destination: String)

@Serializable
data class RuleDetailsRoute(val ruleId: Long)

@Serializable
data class RuleEditorRoute(val ruleId: Long)

fun NavGraphBuilder.detailsScreens(
    onBack: () -> Unit,
    onOpenOffer: (String) -> Unit,
    onOpenRoute: (String, String) -> Unit,
    onEditRule: (Long) -> Unit,
) {
    composable<OfferDetailsRoute> { OfferDetailsScreen(onBack, onOpenRoute) }
    composable<RoutePricesRoute> { RouteScreen(onBack, onOpenOffer) }
    composable<RuleDetailsRoute> { RuleDetailsScreen(onBack, onOpenOffer, onEditRule) }
    composable<RuleEditorRoute> { RuleEditorScreen(onBack) }
}
