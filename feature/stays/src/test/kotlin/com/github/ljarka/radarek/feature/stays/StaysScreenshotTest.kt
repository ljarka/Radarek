package com.github.ljarka.radarek.feature.stays

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.data.StayWatchState
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.GeoPoint
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.StayAlert
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayResults
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import com.github.ljarka.radarek.core.model.WatchedStay
import com.github.ljarka.radarek.core.testing.TallScreen
import com.github.ljarka.radarek.core.testing.appPaparazzi
import com.github.ljarka.radarek.core.testing.snap
import com.github.ljarka.radarek.core.ui.map.StayAreaKind
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class StaysScreenshotTest {
    @get:Rule
    val paparazzi = appPaparazzi()

    private val query = StayQuery.first(Samples.today)
    private val place = Samples.stays[0]
    private val placeWatch = StayWatch(
        StayWatch.placeId(place.id, place.foundParty()),
        StayWatchKind.PLACE,
        place.name,
        placeId = place.id,
        photo = "photo:a",
        checkIn = place.checkIn,
        maxPerNight = 180.0,
    )
    private val region = StayWatch(StayWatch.areaId("mazury"), StayWatchKind.AREA, "Mazury", area = "mazury")
    private val watched = StayWatchState(
        watches = listOf(
            placeWatch,
            region,
            placeWatch.copy(id = "old", name = "Dom pod Dębem", checkIn = LocalDate.parse("2026-12-18")),
        ),
        known = mapOf(
            placeWatch.id to WatchedStay(
                placeWatch.id,
                Samples.now,
                place,
                listOf(DayPrice(LocalDate.parse("2026-12-28"), 209.0), DayPrice(Samples.today, 168.0)),
            ),
            region.id to WatchedStay(region.id, Samples.now, Samples.stays[2].copy(perNight = 139.0)),
        ),
        unread = 2,
    )
    private val state = StaysUiState(Samples.today, query, StayReply.Found(Samples.deals), watched = watched)
    private val silent = BrokenConnection(ConnectionProblem.SERVER_SILENT, throughServer = true)

    private fun shot(dark: Boolean = false, tall: Boolean = false, content: @Composable () -> Unit) {
        val photos: @Composable () -> Unit = {
            CompositionLocalProvider(LocalPhotoSource provides Samples.photos, content = content)
        }
        if (tall) paparazzi.snap(dark, TallScreen, photos) else paparazzi.snap(dark, content = photos)
    }

    private fun tab(state: StaysUiState, tab: StaysTab, dark: Boolean = false, tall: Boolean = false) =
        shot(dark, tall) { StaysContent(state, tab, {}, StaysLinks(), StaysActions()) }

    @Test
    fun deals() = tab(state, StaysTab.DEALS)

    @Test
    fun dealsDarkWhole() = tab(state, StaysTab.DEALS, dark = true, tall = true)

    @Test
    fun dealsNone() = tab(state.copy(reply = StayReply.Found(Samples.deals.copy(deals = emptyList()))), StaysTab.DEALS)

    @Test
    fun dealsBlocked() {
        val blocked = Samples.deals.copy(source = Samples.source.copy(status = RunStatus.BLOCKED_403))
        tab(state.copy(reply = StayReply.Found(blocked)), StaysTab.DEALS)
    }

    @Test
    fun dealsStarting() = tab(state.copy(reply = StayReply.Found(StayDeals(Samples.source))), StaysTab.DEALS)

    @Test
    fun dealsOff() = tab(state.copy(reply = StayReply.Off), StaysTab.DEALS)

    @Test
    fun dealsBrokenWithEarlier() =
        tab(state.copy(reply = StayReply.Failed(silent, Samples.deals)), StaysTab.DEALS, dark = true)

    @Test
    fun dealsBroken() = tab(state.copy(reply = StayReply.Failed(silent)), StaysTab.DEALS)

    @Test
    fun bigMap() = shot { BigDealsMap(Samples.deals.pins(), GeoPoint(49.6, 20.0), {}, {}) }

    @Test
    fun bigMapWholeDark() = shot(dark = true) { BigDealsMap(Samples.deals.pins(), null, {}, {}) }

    @Test
    fun search() = tab(state, StaysTab.SEARCH)

    @Test
    fun searchDark() {
        val family = query.copy(
            areas = listOf("tatry", "bieszczady", "krakow"),
            party = query.party.copy(children = listOf(4, 9)),
            maxPerNight = 250,
            breakfast = true,
        )
        tab(state.copy(query = family), StaysTab.SEARCH, dark = true)
    }

    @Test
    fun watched() = tab(state, StaysTab.WATCHED)

    @Test
    fun watchedDark() = tab(state, StaysTab.WATCHED, dark = true)

    @Test
    fun watchedNone() = tab(state.copy(watched = StayWatchState()), StaysTab.WATCHED)

    @Test
    fun area() = shot(tall = true) { StayAreaContent("tatry", state, StayAreaActions()) }

    @Test
    fun areaDark() = shot(dark = true) { StayAreaContent("tatry", state, StayAreaActions()) }

    @Test
    fun areaUnknown() = shot { StayAreaContent("beskidy", state, StayAreaActions()) }

    private fun results(reply: StayReply<StayResults>?, query: StayQuery = this.query.copy(minRating = 0.0)) =
        StayResultsUiState(query, reply = reply, watches = listOf(placeWatch))

    private val found = StayReply.Found(StayResults(Samples.source, Samples.stays, Samples.now))

    @Test
    fun results() = shot { StayResultsContent(results(found), StayResultsActions()) }

    @Test
    fun resultsDark() = shot(dark = true) { StayResultsContent(results(found), StayResultsActions()) }

    @Test
    fun resultsSearching() = shot { StayResultsContent(results(null), StayResultsActions()) }

    @Test
    fun resultsFilteredOut() =
        shot { StayResultsContent(results(found, query.copy(maxPerNight = 60)), StayResultsActions()) }

    @Test
    fun place() = shot(tall = true) {
        val state = StayPlaceUiState(place.foundParty(), Samples.details.stay, StayReply.Found(Samples.details))
        StayPlaceContent(state.copy(watch = placeWatch), StayPlaceActions())
    }

    @Test
    fun placeLive() = shot(tall = true) {
        val live = Samples.withTwin
        val state = StayPlaceUiState(place.foundParty(), live.stay, StayReply.Found(live), watch = placeWatch)
        StayPlaceContent(state, StayPlaceActions())
    }

    @Test
    fun placeLiveWithoutHistoryDark() = shot(dark = true, tall = true) {
        val live = Samples.withoutTwin
        StayPlaceContent(StayPlaceUiState(place.foundParty(), live.stay, StayReply.Found(live)), StayPlaceActions())
    }

    @Test
    fun resultsLive() = shot {
        val live = StayReply.Found(StayResults(Samples.live, Samples.stays, Samples.now))
        StayResultsContent(results(live), StayResultsActions())
    }

    @Test
    fun resultsStandInDark() = shot(dark = true) {
        val instead = Samples.live.copy(status = RunStatus.BLOCKED_403)
        StayResultsContent(results(StayReply.Found(found.value.copy(instead = instead))), StayResultsActions())
    }

    @Test
    fun placeYoungDark() = shot(dark = true, tall = true) {
        val state = StayPlaceUiState(place.foundParty(), Samples.young.stay, StayReply.Found(Samples.young))
        StayPlaceContent(state, StayPlaceActions())
    }

    @Test
    fun placeChecking() = shot {
        StayPlaceContent(StayPlaceUiState(StayParty(place.checkIn), place, asking = true), StayPlaceActions())
    }

    @Test
    fun pickRegions() = shot { AreaPicker(listOf("tatry", "bieszczady"), {}, {}) }

    @Test
    fun pickCitiesDark() = shot(dark = true) { AreaPicker(listOf("gdansk"), {}, {}, startKind = StayAreaKind.CITY) }

    @Test
    fun pickFromList() = shot { AreaPicker(listOf("tatry"), {}, {}, startWithMap = false) }

    private fun sheet(sheet: StaySheet, dark: Boolean = false) = shot(dark) {
        Surface { SheetContent(sheet, query.copy(party = query.party.copy(children = listOf(1, 7))), Samples.today) {} }
    }

    @Test
    fun sheetDates() = sheet(StaySheet.DATES)

    @Test
    fun sheetPeople() = sheet(StaySheet.PEOPLE, dark = true)

    @Test
    fun sheetFilters() = sheet(StaySheet.FILTERS)

    @Test
    fun alerts() = shot {
        val alert =
            StayAlert(
                "w",
                "Mazury: 139 zł za noc",
                "Willa pod Dębem, Mikołajki, 15 sty – 17 sty",
                place,
                sentAt = Samples.now,
            )
        StayAlertsContent(listOf(alert, alert.copy(title = "${place.name}: 168 zł za noc")), {}, {})
    }

    @Test
    fun alertsNoneDark() = shot(dark = true) { StayAlertsContent(emptyList(), {}, {}) }
}
