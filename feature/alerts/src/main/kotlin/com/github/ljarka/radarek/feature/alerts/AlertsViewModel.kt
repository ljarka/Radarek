package com.github.ljarka.radarek.feature.alerts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.AlertNotifications
import com.github.ljarka.radarek.core.data.AlertRepository
import com.github.ljarka.radarek.core.model.AlertEntry
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AlertsUiState {
    data object Loading : AlertsUiState

    data class Ready(val alerts: List<AlertEntry>) : AlertsUiState
}

@HiltViewModel
class AlertsViewModel @Inject constructor(
    private val alerts: AlertRepository,
    private val notifications: AlertNotifications,
) : ViewModel() {
    val uiState: StateFlow<AlertsUiState> = alerts.alerts.map { AlertsUiState.Ready(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AlertsUiState.Loading)

    fun notificationsAllowed(): Boolean = notifications.allowed()

    fun setMuted(alert: AlertEntry, muted: Boolean) {
        viewModelScope.launch { alerts.setMuted(alert.subjectKey, muted) }
    }
}
