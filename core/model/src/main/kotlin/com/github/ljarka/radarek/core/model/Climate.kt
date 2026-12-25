package com.github.ljarka.radarek.core.model

import kotlin.math.roundToInt

enum class Sky(internal val letter: Char) { SUN('o'), CLOUDS('c'), RAIN('r'), RAINY_SEASON('t'), SNOW('s') }

/** What to expect, not a forecast: the [low] and [high] of an average day in Celsius. */
data class Weather(val sky: Sky, val low: Int, val high: Int)

/** Typical weather at the airports by month. */
object Climate {
    private val byAirport: Map<String, List<Weather>> by lazy {
        AIRPORT_CLIMATE.trim().split(',').associate { row ->
            val parts = row.trim().split(' ')
            parts.first() to parts.drop(1).map(::weather)
        }
    }

    private fun weather(text: String): Weather {
        val at = text.indexOfFirst(Char::isLetter)
        val sky = Sky.entries.single { it.letter == text[at] }
        return Weather(sky, text.take(at).toInt(), text.drop(at + 1).toInt())
    }

    /**
     * One weather for all [airports] in [months] (1 to 12). Null when it would mislead: places or months
     * too different to share it, such as a whole continent or half a year.
     */
    fun typical(airports: Collection<String>, months: Collection<Int>): Weather? {
        val places = airports.mapNotNull(byAirport::get)
        if (places.isEmpty() || months.isEmpty()) return null
        val monthly = months.map { month -> places.map { it[month - 1] } }
        if (monthly.any { places ->
                places.maxOf { it.high } - places.minOf { it.high } > MAX_BETWEEN_PLACES
            }
        ) {
            return null
        }
        val low = monthly.minOf { places -> places.map { it.low }.average() }.roundToInt()
        val high = monthly.maxOf { places -> places.map { it.high }.average() }.roundToInt()
        if (high - low > MAX_BETWEEN_MONTHS) return null
        val sky = monthly.flatten().groupingBy { it.sky }.eachCount().maxBy { it.value }.key
        return Weather(sky, low, high)
    }

    private const val MAX_BETWEEN_PLACES = 10
    private const val MAX_BETWEEN_MONTHS = 22
}
