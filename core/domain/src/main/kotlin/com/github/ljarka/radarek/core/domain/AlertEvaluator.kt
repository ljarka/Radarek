package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.WatchRule

sealed interface AlertDecision {
    /** Worth a notification. [median] is null while there is too little history to compare with. */
    data class Deal(val price: Double, val median: Double?, val dropPct: Double?) : AlertDecision

    data object TooExpensive : AlertDecision

    data class DropTooSmall(val median: Double, val dropPct: Double) : AlertDecision
}

/** Decides whether a price meets a watch rule. Does not know about cooldown: see [AlertDeduplicator]. */
class AlertEvaluator(private val minSamples: Int = DEFAULT_MIN_SAMPLES) {
    /**
     * [history] holds earlier prices of the same route and trip length from the last 60 days, on the
     * same basis as the rule: with baggage when [WatchRule.includeBaggageInAlert] is set.
     */
    fun evaluate(rule: WatchRule, basePrice: Double, baggage: Double, history: List<Double>): AlertDecision {
        val price = if (rule.includeBaggageInAlert) basePrice + baggage else basePrice
        if (price > rule.maxPricePln) return AlertDecision.TooExpensive
        val median = median(history)
        if (median == null || history.size < minSamples) return AlertDecision.Deal(price, null, null)
        val drop = dropVsMedianPct(price, median)
        return if (drop >= rule.minDropVsMedianPct) {
            AlertDecision.Deal(price, median, drop)
        } else {
            AlertDecision.DropTooSmall(median, drop)
        }
    }

    companion object {
        const val DEFAULT_MIN_SAMPLES = 10
    }
}
