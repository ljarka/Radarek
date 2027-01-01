package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWeekend
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.format.shortDayText
import com.github.ljarka.radarek.core.ui.map.StayArea
import com.github.ljarka.radarek.core.ui.map.StayPin
import com.github.ljarka.radarek.core.ui.map.StaysMap
import com.github.ljarka.radarek.core.ui.map.rememberStayAreas
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val MapHeight = 320.dp
private val MapTop = 76.dp
private val MapFade = 40.dp
private const val MAX_ROWS = 5

class StayAreaActions(
    val onBack: () -> Unit = {},
    val onOpenStay: (Stay) -> Unit = {},
    val onSearch: (StayQuery) -> Unit = {},
    val onToggleStay: (Stay) -> Unit = {},
    val onToggleArea: () -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
internal fun StayAreaScreen(
    area: String,
    onBack: () -> Unit,
    onOpenStay: (String, StayParty) -> Unit,
    onSearch: (StayQuery) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: StaysViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val name = rememberStayAreas().name(area)
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    StayAreaContent(
        area,
        state,
        StayAreaActions(
            onBack = onBack,
            onOpenStay = { onOpenStay(it.id, it.foundParty()) },
            onSearch = onSearch,
            onToggleStay = { viewModel.watching.toggle(it, it.foundParty()) },
            onToggleArea = { viewModel.watching.toggleArea(area, name) },
            onRetry = viewModel::refresh,
            onOpenSettings = onOpenSettings,
        ),
    )
}

/** One region: where its cheapest places are and which weekends are cheap. */
@Composable
fun StayAreaContent(area: String, state: StaysUiState, actions: StayAreaActions, modifier: Modifier = Modifier) =
    Surface(
        modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        val region = rememberStayAreas()[area] ?: return@Surface
        val deals = state.deals
        val weekends = deals?.weekends.orEmpty().filter { it.area == area }.sortedBy { it.checkIn }
        val cheapest = weekends.filter { it.stay?.perNight != null }.sortedBy { it.stay?.perNight }
        var chosenDay by rememberSaveable { mutableStateOf<String?>(null) }
        val chosen = weekends.find { it.checkIn.toString() == chosenDay } ?: cheapest.firstOrNull()
        Box {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(bottom = coveredBottom() + Dimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                AreaMap(region, deals, chosen, actions.onOpenStay)
                Column(
                    Modifier.padding(horizontal = Dimens.SpaceM),
                    verticalArrangement = Arrangement.spacedBy(CardGap),
                ) {
                    AreaTitle(region, state, cheapest.firstOrNull())
                    val reply = state.reply
                    when {
                        reply == null -> LoadingState(Modifier.height(MapHeight))

                        deals == null -> NoStays(reply, state.asking, actions.onRetry, actions.onOpenSettings)

                        else -> {
                            if (reply is StayReply.Failed) {
                                ConnectionNotice(
                                    reply.broken,
                                    deals.checkedAt,
                                    asking = state.asking,
                                    onRetry = actions.onRetry,
                                )
                            }
                            SourceNotice(deals.source)
                            if (cheapest.isEmpty()) {
                                Explained(R.string.stays_area_empty, R.string.stays_area_empty_hint)
                            } else {
                                WhenCheap(weekends, chosen) { chosenDay = it.checkIn.toString() }
                                CheapestDates(cheapest.take(MAX_ROWS).mapNotNull { it.stay }, state, actions)
                            }
                            AreaButtons(area, state, chosen, actions)
                        }
                    }
                }
            }
            BackButton(actions.onBack, Modifier.statusBarsPadding().padding(Dimens.SpaceM, Dimens.SpaceS))
        }
    }

@Composable
private fun AreaMap(region: StayArea, deals: StayDeals?, chosen: StayWeekend?, onOpenStay: (Stay) -> Unit) {
    val stays = remember(deals, region, chosen) {
        val all = deals?.deals.orEmpty().filter { it.area == region.id } +
            deals?.weekends.orEmpty().filter { it.area == region.id }.mapNotNull { it.stay }
        (listOfNotNull(chosen?.stay) + all.sortedBy { it.perNight }).filter { it.perNight != null }.distinctBy { it.id }
    }
    StaysMap(
        stays.map { StayPin(it.id, priceText(checkNotNull(it.perNight)), it.at, strong = it.id == chosen?.stay?.id) },
        listOf(region),
        stringResource(R.string.stays_map_of, region.name),
        Modifier.fillMaxWidth().height(MapHeight),
        top = MapTop,
        bottom = MapFade,
        fadeTo = MaterialTheme.colorScheme.background,
    ) { id -> stays.find { it.id == id }?.let(onOpenStay) }
}

@Composable
private fun AreaTitle(region: StayArea, state: StaysUiState, cheapest: StayWeekend?) =
    Column(Modifier.padding(horizontal = Dimens.SpaceXs)) {
        Text(region.name, style = MaterialTheme.typography.headlineMedium)
        val price = cheapest?.stay?.perNight ?: return@Column
        val last = state.deals?.weekends.orEmpty().maxOf { it.checkIn }
        Muted(stringResource(R.string.stays_area_from, priceText(price), shortDayText(last.plusDays(2))))
    }

@Composable
private fun WhenCheap(weekends: List<StayWeekend>, chosen: StayWeekend?, onChoose: (StayWeekend) -> Unit) = SoftCard {
    Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Text(stringResource(R.string.stays_when_cheap), style = MaterialTheme.typography.titleLarge)
        Muted(stringResource(R.string.stays_when_cheap_hint))
        WeekendBars(weekends, chosen, onChoose)
    }
}

@Composable
private fun CheapestDates(stays: List<Stay>, state: StaysUiState, actions: StayAreaActions) = SoftCard {
    Column(Modifier.padding(start = Dimens.SpaceM, top = Dimens.SpaceM, end = Dimens.SpaceXs, bottom = Dimens.SpaceS)) {
        Text(stringResource(R.string.stays_cheapest_dates), style = MaterialTheme.typography.titleLarge)
        stays.forEach { stay ->
            StayRow(
                stay,
                state.watched.watches.has(stay, stay.foundParty()),
                { actions.onToggleStay(stay) },
                { actions.onOpenStay(stay) },
            )
        }
    }
}

@Composable
private fun AreaButtons(area: String, state: StaysUiState, chosen: StayWeekend?, actions: StayAreaActions) {
    val party = StayParty(chosen?.checkIn ?: weekends(state.today).first())
    Button({ actions.onSearch(StayQuery(listOf(area), party, minRating = 0.0)) }, Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.stays_all_on, rangeText(party)))
    }
    val watched = state.watched.watches.any { it.id == StayWatch.areaId(area) }
    OutlinedButton(actions.onToggleArea, Modifier.fillMaxWidth()) {
        Text(stringResource(if (watched) R.string.stays_unwatch_area else R.string.stays_watch_area))
    }
}
