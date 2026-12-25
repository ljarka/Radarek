package com.github.ljarka.radarek.core.model

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.serialization.Serializable

/** One flight bought on its own, as a part of a trip that the server joined from several. Times are local. */
@Serializable
data class Ticket(
    val sourceId: String,
    val airline: String,
    val origin: String,
    val destination: String,
    @Serializable(LocalDateTimeSerializer::class) val departAt: LocalDateTime,
    @Serializable(LocalDateTimeSerializer::class) val arriveAt: LocalDateTime? = null,
    val price: Double,
    val bookingUrl: String,
    @Serializable(LocalDateSerializer::class) val foundOn: LocalDate? = null,
) {
    /** How long one waits for [next] at the airport between them; null when the landing time is not known. */
    fun changeTo(next: Ticket): Duration? = arriveAt?.let { Duration.between(it, next.departAt) }
}
