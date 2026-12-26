package com.github.ljarka.radarek.core.model

import java.time.LocalDate

/** [flights] is false where no civil flights are allowed at all. */
data class TravelWarning(val countries: List<String>, val flights: Boolean)

/**
 * Countries with the highest warning of the Polish foreign ministry (level 4, "Nie jedź") for all of their territory.
 * The ministry changes them often, so the app shows the day of this list. Source and how to update: docs/decisions/0013.
 */
object TravelWarnings {
    val checkedOn: LocalDate = LocalDate.of(2026, 12, 25)

    private val noFlights = setOf("Ukraina")

    private val dangerous = setOf(
        "Afganistan", "Arabia Saudyjska", "Bahrajn", "Białoruś", "Burkina Faso", "Czad",
        "Demokratyczna Republika Konga", "Haiti", "Irak", "Iran", "Izrael", "Jemen", "Korea Północna", "Kuba",
        "Kuwejt", "Liban", "Libia", "Mali", "Mjanma", "Niger", "Republika Środkowoafrykańska", "Rosja", "Somalia",
        "Sudan", "Sudan Południowy", "Syria", "Ukraina",
    )

    /** Airports of all dangerous countries. */
    val airports: Set<String> = Regions.groups.getValue(RegionKind.COUNTRY)
        .filter { it.name in dangerous }.flatMap { it.airports }.toSet()

    /** What to say about the chosen [airports]; countries without flights come first. */
    fun of(airports: Collection<String>): List<TravelWarning> =
        airports.filter(this.airports::contains).mapNotNull(Regions::countryOf).distinct()
            .groupBy { it !in noFlights }.toSortedMap()
            .map { (flights, countries) -> TravelWarning(countries, flights) }
}
