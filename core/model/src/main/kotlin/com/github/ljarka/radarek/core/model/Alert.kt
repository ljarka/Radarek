package com.github.ljarka.radarek.core.model

import java.time.Instant

enum class AlertType { DEAL, HEALTH }

/** One notification that was sent. [subjectKey] is an offer key, or a source id for [AlertType.HEALTH]. */
data class AlertEntry(
    val id: Long = 0,
    val subjectKey: String,
    val watchRuleId: Long? = null,
    val type: AlertType,
    val title: String,
    val message: String,
    val pricePln: Double? = null,
    val medianPricePln: Double? = null,
    val bookingUrl: String? = null,
    val sentAt: Instant,
    val muted: Boolean = false,
)
