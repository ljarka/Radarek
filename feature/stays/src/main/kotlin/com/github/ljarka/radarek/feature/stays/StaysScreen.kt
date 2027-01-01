package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.ui.component.SectionHeader

/** Where this section leads. */
class StaysLinks(
    val onOpenStay: (String, StayParty) -> Unit = { _, _ -> },
    val onOpenArea: (String) -> Unit = {},
    val onSearch: (StayQuery) -> Unit = {},
    val onOpenAlerts: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

class StaysActions(
    val onQuery: (StayQuery) -> Unit = {},
    val onToggleStay: (Stay) -> Unit = {},
    val onSaveWatch: (StayWatch) -> Unit = {},
    val onRemoveWatch: (StayWatch) -> Unit = {},
    val onRetry: () -> Unit = {},
)

enum class StaysTab(val label: Int) {
    DEALS(R.string.stays_tab_deals),
    SEARCH(R.string.stays_tab_search),
    WATCHED(R.string.stays_tab_watched),
}

@Composable
fun StaysScreen(links: StaysLinks, viewModel: StaysViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(StaysTab.DEALS) }
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    WithPhotos(viewModel.photos) {
        StaysContent(
            state,
            tab,
            { tab = it },
            links,
            StaysActions(
                onQuery = viewModel::setQuery,
                onToggleStay = { viewModel.watching.toggle(it, it.foundParty()) },
                onSaveWatch = viewModel.watching::save,
                onRemoveWatch = viewModel.watching::remove,
                onRetry = viewModel::refresh,
            ),
        )
    }
}

/** The server looks for deals always for two adults. */
internal fun Stay.foundParty() = StayParty(checkIn, nights)

@Composable
fun StaysContent(
    state: StaysUiState,
    tab: StaysTab,
    onTab: (StaysTab) -> Unit,
    links: StaysLinks,
    actions: StaysActions,
    modifier: Modifier = Modifier,
) = Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column {
        SectionHeader(
            stringResource(R.string.stays_title),
            StaysTab.entries.map { stringResource(it.label) },
            tab.ordinal,
            { onTab(StaysTab.entries[it]) },
            onBell = links.onOpenAlerts,
            unread = state.watched.unread,
        )
        when (tab) {
            StaysTab.DEALS -> DealsTab(state, links, actions)
            StaysTab.SEARCH -> SearchTab(state, links, actions)
            StaysTab.WATCHED -> WatchedTab(state, links, actions)
        }
    }
}
