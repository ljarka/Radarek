package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.StayWatches
import com.github.ljarka.radarek.core.model.StayAlert
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.MessageState
import com.github.ljarka.radarek.core.ui.component.PageTopBar
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class StayAlertsViewModel @Inject constructor(watches: StayWatches, private val watching: StayWatching) : ViewModel() {
    /** Null while it is being read. */
    val alerts: StateFlow<List<StayAlert>?> = watches.state.map { it.alerts }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_AFTER_MILLIS), null)

    fun setRead() = watching.setRead()
}

@Composable
internal fun StayAlertsScreen(
    onBack: () -> Unit,
    onOpenStay: (String, StayParty) -> Unit,
    viewModel: StayAlertsViewModel = hiltViewModel(),
) {
    val alerts by viewModel.alerts.collectAsStateWithLifecycle()
    LaunchedEffect(alerts) { if (alerts != null) viewModel.setRead() }
    StayAlertsContent(alerts, onBack, { alert ->
        val stay = alert.stay
        onOpenStay(stay.id, StayParty(stay.checkIn, stay.nights, alert.adults, alert.children))
    })
}

/** What the app notified about. */
@Composable
fun StayAlertsContent(
    alerts: List<StayAlert>?,
    onBack: () -> Unit,
    onOpen: (StayAlert) -> Unit,
    modifier: Modifier = Modifier,
) = Scaffold(
    modifier,
    topBar = { PageTopBar(stringResource(R.string.stays_alerts), onBack = onBack) },
) { padding ->
    val content = Modifier.fillMaxSize().padding(padding)
    when {
        alerts == null -> LoadingState(content)

        alerts.isEmpty() ->
            MessageState(
                stringResource(R.string.stays_alerts_none),
                content,
                stringResource(R.string.stays_alerts_none_hint),
            )

        else -> LazyColumn(
            content,
            contentPadding = PaddingValues(Dimens.SpaceM),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            items(alerts) { alert ->
                SoftCard(onClick = { onOpen(alert) }) {
                    Column(
                        Modifier.padding(Dimens.SpaceM),
                        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
                            Text(alert.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Muted(momentText(alert.sentAt))
                        }
                        Text(alert.message, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}
