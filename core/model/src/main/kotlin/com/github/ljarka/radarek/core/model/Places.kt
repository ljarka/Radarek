package com.github.ljarka.radarek.core.model

import java.text.Normalizer

/** Polish city names for the codes people meet most; any other code is shown as it is. */
object Places {
    private val cities: Map<String, String> =
        World.continents.flatMap { it.countries.asList() }.flatMap { it.airports.entries }.associate {
            it.key to
                it.value
        }

    private val airlines = mapOf(
        "FR" to "Ryanair",
        "W6" to "Wizz Air",
        "W4" to "Wizz Air",
        "W9" to "Wizz Air",
        "LO" to "LOT",
    )

    private val sources = mapOf(
        "ryanair" to "ryanair.com",
        "wizzair" to "wizzair.com",
        "lot" to "lot.com",
        "google" to "Google Flights",
        SourceIds.MANUAL to "cena wpisana ręcznie",
        SourceIds.FAKE to "dane testowe",
    )

    private val accents = Regex("\\p{Mn}")
    private val iata = Regex("[A-Z]{3}")

    /** Airports whose city, code or country has [text] in it, ignoring capitals and Polish accents. */
    fun find(text: String): List<String> {
        val wanted = plain(text)
        if (wanted.length < 2) return emptyList()
        return cities.keys.filter { code ->
            code.equals(wanted, ignoreCase = true) || listOfNotNull(city(code), Regions.countryOf(code))
                .any { name ->
                    plain(name).split(' ', '-').any { it.startsWith(wanted) } ||
                        plain(name).startsWith(wanted)
                }
        }
    }

    /** "Łódź" and "lodz" are the same when typing on a phone. */
    fun plain(text: String): String = Normalizer.normalize(text.trim().lowercase(), Normalizer.Form.NFD)
        .replace(accents, "").replace('ł', 'l').replace('ø', 'o')

    fun city(code: String): String = cities[code] ?: code

    /** Where the airport is, for the map; null for a code typed by hand that the app does not know. */
    fun point(code: String): GeoPoint? = AirportPoints.all[code]

    /** Every airport the app knows, biggest markets first. */
    val airports: List<String> get() = cities.keys.toList()

    fun airline(code: String): String = airlines[code] ?: code

    /** Where a price comes from, by [FlightOffer.sourceId]. */
    fun source(id: String): String = sources[id] ?: id

    /** The code in capitals, or null when [text] cannot be an IATA airport code. */
    fun airportCode(text: String): String? = text.trim().uppercase().takeIf(iata::matches)
}
