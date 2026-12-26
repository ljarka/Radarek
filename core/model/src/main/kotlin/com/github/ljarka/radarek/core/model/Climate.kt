package com.github.ljarka.radarek.core.model

import java.time.Month
import kotlin.math.roundToInt

enum class Sky(internal val letter: Char) { SUN('o'), CLOUDS('c'), RAIN('r'), RAINY_SEASON('t'), SNOW('s') }

/** What to expect, not a forecast: the [low] and [high] of an average day in Celsius. */
data class Weather(val sky: Sky, val low: Int, val high: Int)

/** [weather] of everything chosen, or only of an [airport] or a [month] when the rest differs too much. */
data class TypicalWeather(val weather: Weather, val airport: String? = null, val month: Month? = null)

/** Typical weather at the airports by month. */
object Climate {
    private val byAirport: Map<String, List<Weather>> by lazy {
        (AIRPORT_CLIMATE.trim() + "," + AIRPORT_CLIMATE_FAR.trim()).split(',').associate { row ->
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
     * The weather of [airports] in [months] (1 to 12). When one would mislead, because the places or the months
     * differ too much, it is the coldest and the warmest of them. Empty for places the app does not know.
     */
    fun typical(airports: Collection<String>, months: Collection<Int>): List<TypicalWeather> {
        val known = airports.filter(byAirport::containsKey)
        if (known.isEmpty() || months.isEmpty()) return emptyList()
        val differ = months.any { month ->
            val highs = known.map { at(it, month).high }
            highs.max() - highs.min() > MAX_BETWEEN_PLACES
        }
        if (differ) {
            return extremes(known, { code -> months.map { at(code, it).high }.average() }) { code ->
                TypicalWeather(common(listOf(code), months), airport = code)
            }
        }
        val all = common(known, months)
        if (all.high - all.low <= MAX_BETWEEN_MONTHS) return listOf(TypicalWeather(all))
        return extremes(months, { month -> known.map { at(it, month).high }.average() }) { month ->
            TypicalWeather(common(known, listOf(month)), month = Month.of(month))
        }
    }

    private fun at(airport: String, month: Int): Weather = byAirport.getValue(airport)[month - 1]

    private fun common(airports: Collection<String>, months: Collection<Int>): Weather {
        val monthly = months.map { month -> airports.map { at(it, month) } }
        return Weather(
            sky = monthly.flatten().groupingBy { it.sky }.eachCount().maxBy { it.value }.key,
            low = monthly.minOf { places -> places.map { it.low }.average() }.roundToInt(),
            high = monthly.maxOf { places -> places.map { it.high }.average() }.roundToInt(),
        )
    }

    private fun <T> extremes(
        all: Collection<T>,
        warmth: (T) -> Double,
        weather: (T) -> TypicalWeather,
    ): List<TypicalWeather> = listOf(all.minBy(warmth), all.maxBy(warmth)).map(weather)

    private const val MAX_BETWEEN_PLACES = 10
    private const val MAX_BETWEEN_MONTHS = 22
}
