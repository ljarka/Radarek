package com.github.ljarka.radarek.feature.stays

import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StaysViewModelTest {
    private val query = StayQuery.first(Samples.today)

    @Test
    fun startsWithTheNextWeekend() {
        assertEquals(LocalDate.parse("2027-01-08"), query.party.checkIn)
        assertEquals("on a Friday it is the next one", 7, weekends(LocalDate.parse("2027-01-08")).first().dayOfYear - 8)
        assertEquals(8, weekends(Samples.today).size)
    }

    @Test
    fun queryGoesThroughTheAddressOfTheScreen() {
        val full = query.copy(
            party = query.party.copy(children = listOf(4)),
            maxPerNight = 250,
            amenities = setOf(com.github.ljarka.radarek.core.model.StayAmenity.PARKING),
        )
        assertEquals(full, StayQuery.of(full.toText()))
        assertEquals(full.party, StayPlaceRoute("a", full.party).party())
    }

    @Test
    fun filtersHideWithoutForgetting() {
        val found = StayReply.Found(StayResults(Samples.source, Samples.stays))
        val state = StayResultsUiState(query.copy(minRating = 5.0), reply = found)
        assertTrue(state.shown.all { it.rating == 5.0 })
        assertTrue(state.shown.size < Samples.stays.size)
        assertEquals(Samples.stays.size, state.copy(query = state.query.withoutFilters()).shown.size)
    }

    @Test
    fun bestDealStandsOutOnTheMap() {
        val pins = Samples.deals.pins()
        assertEquals("tatry", pins.first().area)
        assertTrue(pins.first().strong)
        assertFalse(pins.last().strong)
        assertEquals("the lowest of its weekends", "168\u00A0zł", pins.first().text)
    }

    @Test
    fun watchKeepsItsParty() {
        val stay = Samples.stays.first()
        val party = StayParty(stay.checkIn, 2, 3, listOf(5))
        val watch = StayWatch(
            StayWatch.placeId(stay.id, party),
            StayWatchKind.PLACE,
            stay.name,
            checkIn = party.checkIn,
            adults = 3,
            children = listOf(5),
        )
        assertTrue(listOf(watch).has(stay, party))
        assertFalse("for other people it is another price", listOf(watch).has(stay, stay.foundParty()))
        assertEquals(party, watch.party())
    }

    @Test
    fun onlyAPlaceWithAHistoryIsWatched() {
        val party = Samples.stays.first().foundParty()
        fun watchable(details: StayDetails) =
            StayPlaceUiState(party, details.stay, StayReply.Found(details)).watchable?.id
        assertEquals("a", watchable(Samples.details))
        assertEquals("the same place in the source that has it", "a", watchable(Samples.withTwin))
        assertNull(watchable(Samples.withoutTwin))
    }

    @Test
    fun datesAcrossMonths() {
        assertEquals("5–7 mar", rangeText(LocalDate.parse("2027-03-05"), LocalDate.parse("2027-03-07")))
        assertEquals("29 sty – 1 lut", rangeText(LocalDate.parse("2027-01-29"), LocalDate.parse("2027-02-01")))
    }
}
