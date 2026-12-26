package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.github.ljarka.radarek.core.data.RuleSuggestion
import com.github.ljarka.radarek.core.domain.DealRating
import com.github.ljarka.radarek.core.domain.LimitSuggestion
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.routeText

/** The limit of a rule with the suggestion under it. */
@Composable
internal fun PriceLimit(rule: WatchRule, state: RuleEditorUiState, actions: RuleEditorActions) {
    PriceField(
        stringResource(R.string.editor_max_price),
        rule.maxPricePln.takeIf { it > 0 },
        actions.onMaxPrice,
    )
    PriceSuggestion(rule.maxPricePln, state.suggestion, state.check, actions)
}

/** Under the limit of a rule: what it could be and why, or why nothing can be suggested. */
@Composable
private fun PriceSuggestion(
    price: Double,
    suggestion: RuleSuggestion?,
    check: PriceCheck,
    actions: RuleEditorActions,
) {
    Column {
        val found = suggestion?.price
        val cheapest = suggestion?.cheapest
        if (found != null) {
            Hint(suggestionText(found, cheapest))
            val limit = found.limit
            if (limit != price) {
                TextButton(onClick = { actions.onMaxPrice(limit) }) {
                    Text(stringResource(R.string.editor_price_use, priceText(limit)))
                }
            }
        } else if (cheapest != null) {
            Hint(
                stringResource(
                    R.string.editor_price_no_fee,
                    priceText(cheapest.price),
                    routeText(cheapest),
                    Places.airline(cheapest.airline),
                ),
            )
        } else {
            Hint(
                stringResource(
                    when (check) {
                        PriceCheck.NOT_ASKED -> R.string.editor_price_unknown
                        PriceCheck.RUNNING -> R.string.editor_price_checking
                        PriceCheck.NOTHING_FOUND -> R.string.editor_price_nothing
                        PriceCheck.FAILED -> R.string.editor_price_failed
                    },
                ),
            )
            if (check != PriceCheck.RUNNING) {
                TextButton(onClick = actions.onCheckPrices) { Text(stringResource(R.string.editor_price_check)) }
            }
        }
    }
}

@Composable
private fun suggestionText(price: LimitSuggestion, flight: FlightOffer?): String {
    val limit = priceText(price.limit)
    val usual = price.usual
    val now = price.cheapestNow?.let { cheapest ->
        flight?.let { stringResource(R.string.editor_price_now, priceText(cheapest), routeText(it)) }
    }
    val why = if (usual == null) {
        val drop = LimitSuggestion.FIRST_DROP_PCT
        stringResource(R.string.editor_price_first, limit, drop, DealRating.NEEDED_DAYS, price.daysSeen)
    } else {
        val lowest = priceText(price.lowest)
        val usually = priceText(usual)
        stringResource(R.string.editor_price_usual, limit, price.daysWithinLimit, price.daysSeen, usually, lowest)
    }
    return listOfNotNull(now, why).joinToString(" ")
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
