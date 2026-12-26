package com.github.ljarka.radarek.feature.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.domain.OfferSort
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.SearchPreset
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.PillTabs
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.theme.Dimens

/** Everything the user can do with the search and its results. */
class SearchActions(
    val onQuery: (SearchQuery) -> Unit = {},
    val onSearch: () -> Unit = {},
    val onSearchWithChanges: () -> Unit = {},
    val onSearchWithoutFilters: () -> Unit = {},
    val onCancel: () -> Unit = {},
    val onOpenForm: () -> Unit = {},
    val onSort: (OfferSort) -> Unit = {},
    val onOpenOffer: (FlightOffer) -> Unit = {},
    val onOpenRoute: (String, String) -> Unit = { _, _ -> },
    val onToggleSaved: (FlightOffer) -> Unit = {},
    val onWatch: (String) -> Unit = {},
    val onCheckAirlines: () -> Unit = {},
    val onSavePreset: (String) -> Unit = {},
    val onRemovePreset: (SearchPreset) -> Unit = {},
    val onSaveGroup: (String) -> Unit = {},
)

enum class HomeTab { SEARCH, DEALS }

/** Where Home leads; `:app` knows the screens. */
class HomeLinks(
    val onOpenOffer: (String) -> Unit = {},
    val onOpenRoute: (String, String) -> Unit = { _, _ -> },
    val onEditRule: (Long) -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

/** The first screen: the search and the deals side by side, or what the search has found. */
@Composable
fun HomeScreen(
    links: HomeLinks,
    viewModel: SearchViewModel = hiltViewModel(),
    dealsViewModel: DealsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deals by dealsViewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var checking by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(HomeTab.SEARCH) }
    LifecycleResumeEffect(Unit) {
        dealsViewModel.refresh()
        onPauseOrDispose {}
    }
    BackHandler(enabled = !state.formOpen, onBack = viewModel::cancel)
    HomeContent(
        state,
        SearchActions(
            onQuery = viewModel::setQuery,
            onSearch = viewModel::search,
            onSearchWithChanges = viewModel::searchWithChanges,
            onSearchWithoutFilters = viewModel::searchWithoutFilters,
            onCancel = viewModel::cancel,
            onOpenForm = viewModel::cancel,
            onSort = viewModel::setSort,
            onOpenOffer = { links.onOpenOffer(it.offerKey) },
            onOpenRoute = links.onOpenRoute,
            onToggleSaved = viewModel::toggleSaved,
            onWatch = { viewModel.watch(it, links.onEditRule) },
            onCheckAirlines = { checking = true },
            onSavePreset = viewModel::savePreset,
            onRemovePreset = viewModel::removePreset,
            onSaveGroup = viewModel::saveGroup,
        ),
        tab = tab,
        onTab = { tab = it },
    ) {
        DealsTab(
            deals,
            DealsActions(
                onOpenRoute = { links.onOpenRoute(it.origin, it.destination) },
                onToggleSaved = viewModel::toggleSaved,
                onOpenSettings = links.onOpenSettings,
                onRetry = dealsViewModel::refresh,
            ),
        )
    }
    if (checking) {
        AirlineCheckSheet(
            query = state.query,
            linksFor = viewModel::airlineLinks,
            onOpen = { context.openAirlinePage(it.url) },
            onSavePrice = { trip, link, airline, price ->
                viewModel.recordPrice(trip, link, airline, price) { offerKey ->
                    checking = false
                    links.onOpenOffer(offerKey)
                }
            },
            onDismiss = { checking = false },
        )
    }
}

@Composable
fun HomeContent(
    state: SearchUiState,
    actions: SearchActions,
    modifier: Modifier = Modifier,
    tab: HomeTab = HomeTab.SEARCH,
    onTab: (HomeTab) -> Unit = {},
    deals: @Composable () -> Unit = {},
) = Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    if (!state.formOpen) return@Surface ResultsScreen(state, actions)
    val covered =
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalBottomBarSpace.current
    Column(Modifier.statusBarsPadding()) {
        Text(
            stringResource(R.string.home_title),
            Modifier.padding(start = Dimens.SpaceM + Dimens.SpaceXs, top = Dimens.SpaceM),
            style = MaterialTheme.typography.headlineMedium,
        )
        PillTabs(
            listOf(stringResource(R.string.home_search), stringResource(R.string.home_deals)),
            tab.ordinal,
            { onTab(HomeTab.entries[it]) },
            Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceM - Dimens.SpaceXs),
        )
        when (tab) {
            HomeTab.SEARCH -> Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.SpaceM).padding(bottom = covered),
            ) {
                if (state.testData) TestDataBanner(Modifier.padding(bottom = Dimens.SpaceS))
                SearchForm(state, actions)
            }

            HomeTab.DEALS -> deals()
        }
    }
}
