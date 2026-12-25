package com.github.ljarka.radarek.core.model

import java.time.Instant

enum class SavedStatus { CONSIDERING, MONITORED, BOUGHT, REJECTED }

/** A bookmarked flight on fixed dates. [MONITORED][SavedStatus.MONITORED] ones are re-checked in the background. */
data class SavedOffer(
    val id: Long = 0,
    val offer: FlightOffer,
    val status: SavedStatus = SavedStatus.CONSIDERING,
    val note: String = "",
    val savedAt: Instant,
    val alertTargetPricePln: Double? = null,
)
