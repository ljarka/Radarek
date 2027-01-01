package com.github.ljarka.radarek.feature.alerts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.MessageState
import com.github.ljarka.radarek.core.ui.component.PageTopBar
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.component.openNotificationSettings
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.theme.Dimens

class AlertsActions(
    val onBack: () -> Unit = {},
    val onOpenOffer: (String) -> Unit = {},
    val onOpenAirline: (String) -> Unit = {},
    val onAllowNotifications: () -> Unit = {},
    val onMuted: (AlertEntry, Boolean) -> Unit = { _, _ -> },
)

@Composable
fun AlertsScreen(onBack: () -> Unit, onOpenOffer: (String) -> Unit, viewModel: AlertsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(viewModel.notificationsAllowed()) }
    LifecycleResumeEffect(Unit) {
        allowed = viewModel.notificationsAllowed()
        onPauseOrDispose {}
    }
    val actions = AlertsActions(
        onBack = onBack,
        onOpenOffer = onOpenOffer,
        onOpenAirline = context::openAirlinePage,
        onAllowNotifications = context::openNotificationSettings,
        onMuted = viewModel::setMuted,
    )
    AlertsContent(state, allowed, actions)
}

@Composable
fun AlertsContent(
    state: AlertsUiState,
    notificationsAllowed: Boolean,
    actions: AlertsActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { PageTopBar(stringResource(R.string.alerts_title), onBack = actions.onBack) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (!notificationsAllowed) NotificationsOff(actions.onAllowNotifications)
            Alerts(state, actions)
        }
    }
}

@Composable
private fun NotificationsOff(onAllow: () -> Unit) {
    SectionCard(null, Modifier.padding(Dimens.SpaceM)) {
        Text(stringResource(R.string.alerts_notifications_off))
        Button(onClick = onAllow) { Text(stringResource(R.string.alerts_notifications_allow)) }
    }
}

@Composable
private fun Alerts(state: AlertsUiState, actions: AlertsActions) {
    val content = Modifier.fillMaxSize()
    when (state) {
        AlertsUiState.Loading -> LoadingState(content)

        is AlertsUiState.Ready -> if (state.alerts.isEmpty()) {
            MessageState(stringResource(R.string.alerts_empty), content, stringResource(R.string.alerts_empty_hint))
        } else {
            LazyColumn(
                content,
                contentPadding = PaddingValues(
                    start = Dimens.SpaceM,
                    top = Dimens.SpaceS,
                    end = Dimens.SpaceM,
                    bottom = LocalBottomBarSpace.current + Dimens.SpaceM,
                ),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
            ) {
                items(state.alerts, key = { it.id }) { AlertCard(it, actions) }
            }
        }
    }
}

@Composable
private fun AlertCard(alert: AlertEntry, actions: AlertsActions) {
    val deal = alert.type != AlertType.HEALTH
    val colors = MaterialTheme.colorScheme
    SoftCard(onClick = if (deal) ({ actions.onOpenOffer(alert.subjectKey) }) else null) {
        Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (deal) Icons.Filled.Notifications else Icons.Filled.Warning,
                    stringResource(if (deal) R.string.alerts_deal else R.string.alerts_health),
                    tint = if (deal) colors.secondary else colors.onSurfaceVariant,
                )
                Text(alert.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(
                    momentText(alert.sentAt),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant,
                )
            }
            Text(alert.message, style = MaterialTheme.typography.bodyMedium)
            Row {
                alert.bookingUrl?.let { url ->
                    TextButton(onClick = { actions.onOpenAirline(url) }) { Text(stringResource(R.string.alerts_buy)) }
                }
                TextButton(onClick = { actions.onMuted(alert, !alert.muted) }) {
                    Text(stringResource(if (alert.muted) R.string.alerts_unmute else R.string.alerts_mute))
                }
            }
        }
    }
}
