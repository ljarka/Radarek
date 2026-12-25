package com.github.ljarka.radarek.core.model

import java.time.Instant

enum class AlertType {
    /** A price that meets a watch rule or the target of a favourite. */
    DEAL,

    /** A deal that the server found without a rule. At most one a day. */
    EXCEPTIONAL,

    /** A source that stopped bringing prices. */
    HEALTH,
}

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
