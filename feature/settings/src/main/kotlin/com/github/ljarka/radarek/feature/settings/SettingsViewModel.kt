package com.github.ljarka.radarek.feature.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.ljarka.radarek.core.data.AlertNotifications
import com.github.ljarka.radarek.core.data.AppSettings
import com.github.ljarka.radarek.core.data.ConnectionDoctor
import com.github.ljarka.radarek.core.data.IdeaRepository
import com.github.ljarka.radarek.core.data.ScanScheduler
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.SourceRegistry
import com.github.ljarka.radarek.core.data.SourceRunRepository
import com.github.ljarka.radarek.core.data.TestDataCleaner
import com.github.ljarka.radarek.core.data.WatchBackup
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.SourceInfo
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import com.github.ljarka.radarek.core.sources.ServerAccess
import com.github.ljarka.radarek.core.sources.ServerHealth
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SourceRow(val info: SourceInfo, val enabled: Boolean, val lastRun: SourceRun?)

sealed interface ServerCheck {
    data object Running : ServerCheck

    data class Connected(val health: ServerHealth) : ServerCheck

    data class Failed(val broken: BrokenConnection) : ServerCheck
}

/** The outcome of an export or import, shown once. */
sealed interface BackupResult {
    data object Exported : BackupResult

    data class Imported(val added: Int) : BackupResult

    data object Failed : BackupResult
}

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val sources: List<SourceRow> = emptyList(),
    val serverCheck: ServerCheck? = null,
    val backupResult: BackupResult? = null,
    val version: String = "",
)

private data class Checks(val server: ServerCheck? = null, val backup: BackupResult? = null)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val registry: SourceRegistry,
    runs: SourceRunRepository,
    private val scheduler: ScanScheduler,
    private val notifications: AlertNotifications,
    private val backup: WatchBackup,
    private val cleaner: TestDataCleaner,
    private val client: RemoteScraperClient,
    private val ideas: IdeaRepository,
    private val doctor: ConnectionDoctor,
) : ViewModel() {
    private val checks = MutableStateFlow(Checks())
    private val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()

    val uiState: StateFlow<SettingsUiState> = combine(settings.settings, runs.latest, checks) {
            settings,
            latest,
            checks,
        ->
        SettingsUiState(
            settings = settings,
            sources = registry.real.map {
                SourceRow(it.info, it.info.id !in settings.disabledSources, latest[it.info.id])
            },
            serverCheck = checks.server,
            backupResult = checks.backup,
            version = version,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState(version = version))

    /** Saves the change; a new interval or network rule takes effect at once. */
    fun change(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            val before = settings.current()
            settings.update(transform)
            val after = settings.current()
            if (before.scanIntervalHours != after.scanIntervalHours ||
                before.wifiOnly != after.wifiOnly
            ) {
                scheduler.schedule(after)
            }
            if (before.testData && !after.testData) cleaner.clean()
        }
    }

    /** Saves the server and asks it who it is. A different server does not know the cursor and starts from its beginning. */
    fun connectServer(url: String, token: String) {
        viewModelScope.launch {
            settings.update { it.copy(serverUrl = url.trim(), serverToken = token.trim()) }
            checks.update { it.copy(server = ServerCheck.Running) }
            val result = askServer(ServerAccess(url, token.trim()))
            checks.update { it.copy(server = result) }
            if (result is ServerCheck.Connected) ideas.sync()
        }
    }

    /** Shows how the server and its sources are doing now, without waiting for the user to press anything. */
    fun refreshServer() {
        viewModelScope.launch {
            val current = settings.current()
            if (!current.serverOn ||
                checks.value.server == ServerCheck.Running
            ) {
                return@launch
            }
            val result = askServer(current.serverAccess)
            checks.update { if (it.server == ServerCheck.Running) it else it.copy(server = result) }
        }
    }

    private suspend fun askServer(access: ServerAccess): ServerCheck = try {
        ServerCheck.Connected(client.health(access))
    } catch (e: RemoteScraperException) {
        ServerCheck.Failed(doctor.diagnose(e))
    }

    fun notificationsAllowed(): Boolean = notifications.allowed()

    fun sendTestNotification() = notifications.sendTest()

    fun exportRules(file: Uri) = runBackup {
        val text = backup.export()
        withContext(Dispatchers.IO) {
            context.contentResolver.openOutputStream(file, "wt")?.use { it.write(text.encodeToByteArray()) }
        } ?: return@runBackup BackupResult.Failed
        BackupResult.Exported
    }

    fun importRules(file: Uri) = runBackup {
        val text = withContext(Dispatchers.IO) {
            context.contentResolver.openInputStream(file)?.use { it.readBytes().decodeToString() }
        }
        text?.let { backup.import(it) }?.let(BackupResult::Imported) ?: BackupResult.Failed
    }

    private fun runBackup(action: suspend () -> BackupResult) {
        viewModelScope.launch {
            val result = try {
                action()
            } catch (_: IOException) {
                BackupResult.Failed
            } catch (_: SecurityException) {
                BackupResult.Failed
            }
            checks.update { it.copy(backup = result) }
        }
    }
}
