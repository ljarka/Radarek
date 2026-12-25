package com.github.ljarka.radarek.core.model

/**
 * What is being chosen: whole [areas] and airports tapped one by one. A search takes up to [limit] airports, so
 * the areas share what the single ones leave, the largest airports of all of them first. An area never blocks a choice.
 */
data class PlacesChoice(val areas: List<AirportGroup>, val singles: List<String>, val limit: Int = Int.MAX_VALUE) {
    /** Everything inside the chosen areas, also airports over the limit. */
    val covered: Set<String> = areas.flatMap { it.airports }.toSet() + singles

    val airports: List<String> =
        singles + AirportSizes.largestFirst(covered - singles.toSet()).take(limit - singles.size)

    /** Taps [group]: in when something is missing, out when all of it is there. Null when there is no room for it. */
    fun toggled(group: AirportGroup): PlacesChoice? {
        val single = group.airports.singleOrNull()
        val isIn = if (single != null) single in airports else covered.containsAll(group.airports)
        return when {
            isIn -> without(group.airports)
            singles.size >= limit -> null
            single != null -> copy(singles = singles + single)
            else -> copy(areas = areas.filterNot { group.airports.containsAll(it.airports) } + group)
        }
    }

    fun without(out: Collection<String>): PlacesChoice {
        val kept = areas.map { area ->
            val left = area.airports - out.toSet()
            if (left.size == area.airports.size) area else AirportGroup(area.name.removeSuffix(PART) + PART, left)
        }
        return copy(areas = kept.filter { it.airports.isNotEmpty() }, singles = singles - out.toSet())
    }

    companion object {
        private const val PART = ", część"

        /** Reads a choice back from its [airports], for example when a saved search is opened. */
        fun of(
            airports: List<String>,
            limit: Int = Int.MAX_VALUE,
            own: List<AirportGroup> = emptyList(),
        ): PlacesChoice {
            if (airports.size == limit) limited(airports, limit, own)?.let { return it }
            val summary = Regions.summarize(airports, own)
            return PlacesChoice(summary.groups, summary.airports, limit)
        }

        /** Areas whose largest airports are exactly these [airports], with as few single ones as possible. */
        private fun limited(airports: List<String>, limit: Int, own: List<AirportGroup>): PlacesChoice? {
            val continents = Regions.groups.getValue(RegionKind.CONTINENT)
            val several = (0 until (1 shl continents.size)).map { bits ->
                continents.filterIndexed { index, _ -> bits shr index and 1 == 1 }
            }
            return ((own + Regions.groups.values.flatten()).map(::listOf) + several).mapNotNull { areas ->
                val largest = AirportSizes.largestFirst(areas.flatMap { it.airports }.toSet()).take(limit)
                PlacesChoice(areas, airports - largest.toSet(), limit).takeIf {
                    // Any thirty airports hold the largest ones of some small region: that alone means nothing.
                    it.singles.size <= limit / 2 && it.covered.size > limit && it.airports.toSet() == airports.toSet()
                }
            }.minByOrNull { it.singles.size }
        }
    }
}
