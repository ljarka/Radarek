package com.github.ljarka.radarek.core.domain

import com.github.ljarka.radarek.core.model.WatchRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertEvaluatorTest {
    private val evaluator = AlertEvaluator()
    private val rule =
        WatchRule(name = "Barcelona", origins = listOf("WMI"), maxPricePln = 380.0, minDropVsMedianPct = 25)

    private fun history(samples: Int, price: Double = 400.0) = List(samples) { price }

    @Test
    fun priceAboveTheLimitNeverAlerts() {
        assertEquals(AlertDecision.TooExpensive, evaluator.evaluate(rule, 380.01, 0.0, history(20, 1000.0)))
    }

    @Test
    fun priceEqualToTheLimitAlerts() {
        assertTrue(evaluator.evaluate(rule, 380.0, 0.0, emptyList()) is AlertDecision.Deal)
    }

    @Test
    fun withTooLittleHistoryOnlyTheLimitCounts() {
        val decision = evaluator.evaluate(rule, 370.0, 0.0, history(9)) as AlertDecision.Deal
        assertNull(decision.median)
    }

    @Test
    fun fromTenSamplesTheDropIsRequiredToo() {
        assertTrue(evaluator.evaluate(rule, 301.0, 0.0, history(10)) is AlertDecision.DropTooSmall)
        val deal = evaluator.evaluate(rule, 300.0, 0.0, history(10)) as AlertDecision.Deal
        assertEquals(400.0, deal.median!!, 0.0)
        assertEquals(25.0, deal.dropPct!!, 1e-9)
    }

    @Test
    fun baggageCountsOnlyWhenTheRuleSaysSo() {
        assertTrue(evaluator.evaluate(rule, 250.0, 200.0, emptyList()) is AlertDecision.Deal)
        val withBaggage = rule.copy(includeBaggageInAlert = true)
        assertEquals(AlertDecision.TooExpensive, evaluator.evaluate(withBaggage, 250.0, 200.0, emptyList()))
        assertEquals(
            330.0,
            (evaluator.evaluate(withBaggage, 130.0, 200.0, emptyList()) as AlertDecision.Deal).price,
            0.0,
        )
    }

    @Test
    fun baggageFeeIsHalvedOneWayAndZeroForUnknownAirlines() {
        val fees = BaggageFees(mapOf("FR" to 200.0))
        assertEquals(200.0, fees.estimate("FR", roundTrip = true), 0.0)
        assertEquals(100.0, fees.estimate("FR", roundTrip = false), 0.0)
        assertEquals(0.0, fees.estimate("LO", roundTrip = true), 0.0)
        assertEquals(150.0, fees.copy(clubDiscountPln = mapOf("FR" to 50.0)).estimate("FR", roundTrip = true), 0.0)
    }
}
