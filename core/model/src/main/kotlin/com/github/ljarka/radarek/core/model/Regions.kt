package com.github.ljarka.radarek.core.model

import java.text.Collator
import java.util.Locale

enum class RegionKind { COUNTRY, REGION, ARCHIPELAGO, CONTINENT }

/** Ready groups of airports, so that "Greece" or "Canary Islands" is one choice instead of many codes. */
object Regions {
    private val countries = World.continents.flatMap { continent ->
        continent.countries.map { AirportGroup(it.name, it.airports.keys.toList()) }
    }

    private val regions = listOf(
        ofCountries("Bałkany", "Chorwacja", "Bośnia i Hercegowina", "Serbia", "Czarnogóra", "Albania", "Kosowo") +
            ofCountries("", "Macedonia Północna", "Bułgaria", "Grecja"),
        ofCountries("Beneluks", "Belgia", "Holandia", "Luksemburg"),
        ofCountries("Bliski Wschód", "Izrael", "Jordania", "Zjednoczone Emiraty Arabskie", "Arabia Saudyjska") +
            ofCountries("", "Katar", "Oman"),
        ofCountries("Europa Środkowa", "Czechy", "Słowacja", "Węgry", "Austria", "Szwajcaria", "Słowenia"),
        ofCountries("Kaukaz", "Gruzja", "Armenia", "Azerbejdżan"),
        ofCountries("Kraje bałtyckie", "Litwa", "Łotwa", "Estonia"),
        ofCountries("Półwysep Iberyjski", "Hiszpania", "Portugalia") - ATLANTIC - BALEARIC,
        ofCountries("Skandynawia i Północ", "Norwegia", "Szwecja", "Dania", "Finlandia", "Islandia", "Wyspy Owcze"),
        AirportGroup("Sycylia i Sardynia", SICILY + SARDINIA),
        ofCountries("Wyspy Brytyjskie", "Wielka Brytania", "Irlandia"),
    )

    private val archipelagos = listOf(
        AirportGroup("Azory", listOf("PDL", "TER")),
        AirportGroup("Baleary", BALEARIC),
        AirportGroup("Cyklady", listOf("JTR", "JMK")),
        AirportGroup("Dodekanez", listOf("RHO", "KGS", "AOK")),
        AirportGroup("Madera i Porto Santo", listOf("FNC", "PXO")),
        AirportGroup("Wyspy Jońskie", listOf("CFU", "ZTH", "EFL")),
        AirportGroup("Wyspy Kanaryjskie", CANARY),
        AirportGroup("Wyspy Zielonego Przylądka", listOf("SID", "BVC")),
    )

    val groups: Map<RegionKind, List<AirportGroup>> = mapOf(
        RegionKind.CONTINENT to World.continents.map { continent ->
            AirportGroup(continent.name, continent.countries.flatMap { it.airports.keys })
        },
        RegionKind.REGION to regions,
        RegionKind.COUNTRY to countries.sortedWith(compareBy(polish) { it.name }),
        RegionKind.ARCHIPELAGO to archipelagos,
    )

    /**
     * Pieces of the map with their airports: every country, with its far islands apart, so that Tenerife is
     * not painted when only mainland Spain was chosen. scripts/world-map/build.js gives shapes the same names.
     */
    val zones: Map<String, List<String>> = buildMap {
        val islands = archipelagos.filter { it.name in ISLANDS_APART }.associate { it.name to it.airports } +
            mapOf("Sycylia" to SICILY, "Sardynia" to SARDINIA)
        val apart = islands.values.flatten().toSet()
        countries.forEach { put(it.name, it.airports - apart) }
        putAll(islands)
    }

    /** Groups that cover the whole map on one level. Where nobody drew a region, the country stands for it. */
    val onMap: Map<RegionKind, List<AirportGroup>> = groups.mapValues { (kind, ready) ->
        if (kind != RegionKind.REGION) return@mapValues ready
        (archipelagos + countries).fold(ready) { all, next ->
            val covered = all.flatMap { it.airports }.toSet()
            if (covered.containsAll(next.airports) || (next in archipelagos && next.airports.any(covered::contains))) {
                all
            } else {
                all + next
            }
        }
    }

    /** What a tap near [airport] means on this level of the map. */
    fun on(kind: RegionKind, airport: String): AirportGroup? =
        onMap.getValue(kind).firstOrNull { airport in it.airports }

    /** What was chosen, in as few names as possible: whole groups first, then the airports left over. */
    data class Summary(val groups: List<AirportGroup>, val airports: List<String>)

    fun summarize(selected: List<String>, own: List<AirportGroup> = emptyList()): Summary {
        var left = selected.toSet()
        val named = mutableListOf<AirportGroup>()
        (own + groups.values.flatten()).filter { it.airports.size > 1 }
            // The user's own name wins over a ready one of the same size.
            .sortedByDescending { it.airports.size }
            .forEach { group ->
                if (left.containsAll(group.airports)) {
                    named += group
                    left = left - group.airports.toSet()
                }
            }
        return Summary(named, selected.filter { it in left })
    }

    /** Groups with a word that starts with [text]; accents and capitals do not matter. */
    fun find(text: String): List<AirportGroup> {
        val wanted = Places.plain(text)
        return groups.values.flatten().distinctBy { it.airports.toSet() }
            .filter { group -> Places.plain(group.name).let { it.startsWith(wanted) || " $wanted" in it } }
    }

    fun countryOf(airport: String): String? = countries.firstOrNull { airport in it.airports }?.name

    private fun ofCountries(name: String, vararg members: String) =
        AirportGroup(name, members.flatMap { member -> countries.single { it.name == member }.airports })

    private operator fun AirportGroup.plus(other: AirportGroup) = copy(airports = airports + other.airports)

    private operator fun AirportGroup.minus(without: List<String>) = copy(airports = airports - without.toSet())
}

private val CANARY = listOf("TFS", "TFN", "LPA", "ACE", "FUE", "SPC")
private val BALEARIC = listOf("PMI", "IBZ", "MAH")
private val ATLANTIC = CANARY + listOf("FNC", "PXO", "PDL", "TER")
private val SICILY = listOf("CTA", "PMO", "TPS")
private val SARDINIA = listOf("CAG", "OLB", "AHO")
private val ISLANDS_APART = setOf("Wyspy Kanaryjskie", "Baleary", "Azory", "Madera i Porto Santo")
private val polish: Comparator<Any> = Collator.getInstance(Locale.forLanguageTag("pl"))
