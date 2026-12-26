package com.github.ljarka.radarek.feature.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.AppSettings
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.PageTopBar
import com.github.ljarka.radarek.core.ui.component.TestDataBanner
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.component.openNotificationSettings
import com.github.ljarka.radarek.core.ui.theme.Dimens

private const val REPOSITORY = "https://github.com/ljarka/Radarek"
private const val BACKUP_FILE = "radarek-reguly.json"

class SettingsActions(
    val onChange: ((AppSettings) -> AppSettings) -> Unit = {},
    val onConnectServer: (String, String) -> Unit = { _, _ -> },
    val onAllowNotifications: () -> Unit = {},
    val onTestNotification: () -> Unit = {},
    val onExport: () -> Unit = {},
    val onImport: () -> Unit = {},
    val onOpenIdeas: () -> Unit = {},
    val onObtainium: () -> Unit = {},
)

@Composable
fun SettingsScreen(onOpenIdeas: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(viewModel.notificationsAllowed()) }
    // The user may come back from Android's own notification settings.
    LifecycleResumeEffect(Unit) {
        allowed = viewModel.notificationsAllowed()
        viewModel.refreshServer()
        onPauseOrDispose {}
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed = viewModel.notificationsAllowed()
        // Android stops asking after two refusals; its settings are then the only way.
        if (!granted) context.openNotificationSettings()
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file ->
        file?.let(viewModel::exportRules)
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        file?.let(viewModel::importRules)
    }
    SettingsContent(
        state = state,
        notificationsAllowed = allowed,
        actions = SettingsActions(
            onChange = viewModel::change,
            onConnectServer = viewModel::connectServer,
            onAllowNotifications = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.openNotificationSettings()
                }
            },
            onTestNotification = viewModel::sendTestNotification,
            onExport = { export.launch(BACKUP_FILE) },
            onImport = { import.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
            onOpenIdeas = onOpenIdeas,
            onObtainium = context::openObtainium,
        ),
    )
}

/** Adds this app in Obtainium, or shows the releases when Obtainium is not installed. */
private fun Context.openObtainium() {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, "obtainium://add/$REPOSITORY".toUri()))
    } catch (_: ActivityNotFoundException) {
        openAirlinePage("$REPOSITORY/releases")
    }
}

@Composable
fun SettingsContent(
    state: SettingsUiState,
    notificationsAllowed: Boolean,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = { PageTopBar(stringResource(R.string.settings_title)) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(
                padding,
            ).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS)
                .padding(bottom = LocalBottomBarSpace.current),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
        ) {
            if (state.settings.testData) TestDataBanner()
            IdeasSection(actions.onOpenIdeas)
            NotificationsSection(state.settings, notificationsAllowed, actions)
            ScanSection(state.settings, actions.onChange)
            // With the server on nobody asks the phone's own sources.
            if (!state.settings.serverOn) SourcesSection(state, actions.onChange)
            ServerSection(state, actions)
            BaggageSection(state.settings, actions.onChange)
            RulesSection(state.backupResult, actions)
            AboutSection(state, actions)
        }
    }
}
