package com.github.ljarka.radarek.core.ui.format

import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.HourRange
import com.github.ljarka.radarek.core.model.MAX_ORIGINS
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.PlacesChoice
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val polish: Locale = Locale.forLanguageTag("pl")
private val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", polish)
private val shortDay = DateTimeFormatter.ofPattern("d MMM", polish)
private val monthFormat = DateTimeFormatter.ofPattern("MMM", polish)
private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
private val momentFormat = DateTimeFormatter.ofPattern("d MMM, HH:mm", polish)

/** `1 263 zł` with non-breaking spaces: whole zloty, because nobody compares flights by the grosz. */
fun priceText(pln: Double): String = "%,d".format(polish, pln.roundToInt()) + "\u00A0zł"

fun dayText(date: LocalDate): String = date.format(dayFormat)

/** `14–17`; [monthsText] tells the months. */
fun daysOfMonthText(depart: LocalDate, back: LocalDate?): String =
    if (back == null || back == depart) depart.dayOfMonth.toString() else "${depart.dayOfMonth}–${back.dayOfMonth}"

/** `styczeń`. */
fun monthName(month: Month): String = month.getDisplayName(TextStyle.FULL_STANDALONE, polish)

/** `STY` or `STY/LUT`. */
fun monthsText(depart: LocalDate, back: LocalDate?): String =
    listOfNotNull(depart, back).map { it.format(monthFormat).uppercase(polish) }.distinct().joinToString("/")

fun shortDayText(date: LocalDate): String = date.format(shortDay)

fun timeText(time: LocalTime): String = time.format(timeFormat)

fun momentText(at: Instant, zone: ZoneId = ZoneId.systemDefault()): String = at.atZone(zone).format(momentFormat)

private val shortWeekdays = listOf("pn", "wt", "śr", "cz", "pt", "sb", "nd")

fun weekdayText(day: DayOfWeek): String = shortWeekdays[day.ordinal]

/** The full name, for screen readers. */
fun weekdayName(day: DayOfWeek): String = day.getDisplayName(TextStyle.FULL_STANDALONE, polish)

/** `czw. 14 sty – nd. 17 sty`. */
fun datesText(depart: LocalDate, back: LocalDate?): String =
    if (back == null) dayText(depart) else "${dayText(depart)} – ${dayText(back)}"

private const val MAX_PLACES = 3
private val WARSAW = listOf("WAW", "WMI")

/** "Grecja, Wyspy Kanaryjskie, Barcelona +2": whole countries and regions by their own names. */
fun placesText(airports: List<String>): String {
    val chosen = PlacesChoice.of(airports, MAX_ORIGINS)
    val bothWarsaw = chosen.singles.containsAll(WARSAW)
    val cities = chosen.singles.map { if (bothWarsaw && it in WARSAW) "Warszawa" else Places.city(it) }.distinct()
    val names = chosen.areas.map { it.name } + cities
    val rest = names.size - MAX_PLACES
    return names.take(MAX_PLACES).joinToString() + if (rest > 0) " +$rest" else ""
}

/** `16:00–24:00`. */
fun hoursText(hours: HourRange): String = "%02d:00–%02d:00".format(polish, hours.from, hours.to)

fun routeText(offer: FlightOffer): String = "${Places.city(offer.origin)} → ${Places.city(offer.destination)}"

fun daysText(days: Int): String = if (days == 1) "1 dzień" else "$days dni"
