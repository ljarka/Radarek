package com.github.ljarka.radarek.core.model

import java.time.LocalTime
import kotlinx.serialization.Serializable

/** Departures from [from]:00 until just before [to]:00. The whole day means that the time does not matter. */
@Serializable
data class HourRange(val from: Int = 0, val to: Int = DAY) {
    val isAny: Boolean get() = from == 0 && to == DAY
    val isValid: Boolean get() = from in 0 until to && to <= DAY

    /** An unknown time passes: hiding a price only because its time is missing would mislead more. */
    operator fun contains(time: LocalTime?): Boolean = time == null || time.hour in from until to

    companion object {
        const val DAY = 24
    }
}
