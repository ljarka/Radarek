package com.github.ljarka.radarek.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.github.ljarka.radarek.core.data.AppSettings
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.component.RunStatusTag
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SwitchRow
import com.github.ljarka.radarek.core.ui.component.ToggleChip
import com.github.ljarka.radarek.core.ui.component.TrustTag
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val Intervals = listOf(1, 4, 6, 12, 24)

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
internal fun IdeasSection(onOpen: () -> Unit) {
    SectionCard(stringResource(R.string.settings_ideas)) {
        Hint(stringResource(R.string.settings_ideas_hint))
        Button(onClick = onOpen) { Text(stringResource(R.string.settings_ideas_open)) }
    }
}

@Composable
internal fun NotificationsSection(settings: AppSettings, allowed: Boolean, actions: SettingsActions) {
    SectionCard(stringResource(R.string.settings_notifications)) {
        if (allowed) {
            OutlinedButton(onClick = actions.onTestNotification) {
                Text(stringResource(R.string.settings_notifications_test))
            }
        } else {
            Hint(stringResource(R.string.settings_notifications_off))
            Button(onClick = actions.onAllowNotifications) {
                Text(stringResource(R.string.settings_notifications_allow))
            }
        }
        // Only the server looks for deals by itself.
        if (settings.dataMode == DataMode.SELF_HOSTED) {
            SwitchRow(
                stringResource(R.string.settings_exceptional),
                settings.exceptionalDeals,
                { on -> actions.onChange { it.copy(exceptionalDeals = on) } },
                supporting = stringResource(R.string.settings_exceptional_hint),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScanSection(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard(stringResource(R.string.settings_scan)) {
        Text(stringResource(R.string.settings_interval))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            // Every hour is only for asking the user's own server, never the airlines.
            Intervals.filter { it > 1 || settings.dataMode == DataMode.SELF_HOSTED }.forEach { hours ->
                ToggleChip(stringResource(R.string.settings_hours, hours), hours == settings.scanIntervalHours) {
                    onChange { it.copy(scanIntervalHours = hours) }
                }
            }
        }
        SwitchRow(stringResource(R.string.settings_wifi), settings.wifiOnly, { on ->
            onChange { it.copy(wifiOnly = on) }
        })
        Hint(stringResource(R.string.settings_scan_hint))
    }
}

@Composable
internal fun SourcesSection(state: SettingsUiState, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard(stringResource(R.string.settings_sources)) {
        state.sources.forEach { row ->
            SourceItem(row) { on ->
                onChange {
                    it.copy(
                        disabledSources = if (on) {
                            it.disabledSources - row.info.id
                        } else {
                            it.disabledSources +
                                row.info.id
                        },
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        Hint(stringResource(R.string.settings_trust_hint))
        SwitchRow(
            stringResource(R.string.settings_test_data),
            state.settings.testData,
            { on -> onChange { it.copy(testData = on) } },
            supporting = stringResource(R.string.settings_test_data_hint),
        )
    }
}

@Composable
private fun SourceItem(row: SourceRow, onEnabled: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.info.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (row.info.trust != SourceTrust.DEEP_LINK_ONLY) {
                val label = stringResource(R.string.settings_source_switch, row.info.name)
                Switch(row.enabled, onEnabled, Modifier.semantics { contentDescription = label })
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrustTag(row.info.trust)
            row.lastRun?.let { RunStatusTag(it.status) }
        }
        row.lastRun?.let { run ->
            Hint(stringResource(R.string.settings_last_run, momentText(run.ranAt), run.offersFound, run.durationMs))
            run.errorMessage?.let { Hint(it) }
        }
    }
}

@Composable
internal fun ServerSection(state: SettingsUiState, actions: SettingsActions) {
    val settings = state.settings
    var url by rememberSaveable(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var token by rememberSaveable(settings.serverToken) { mutableStateOf(settings.serverToken) }
    SectionCard(stringResource(R.string.settings_server)) {
        Hint(stringResource(R.string.settings_server_hint))
        OutlinedTextField(
            url,
            { url = it },
            label = { Text(stringResource(R.string.settings_server_url)) },
            placeholder = { Text(stringResource(R.string.settings_server_url_example)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            token,
            { token = it },
            label = { Text(stringResource(R.string.settings_server_token)) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (sendsKeyInTheOpen(url)) {
            Text(
                stringResource(R.string.settings_server_cleartext),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Button(
            onClick = { actions.onConnectServer(url, token) },
            enabled = url.isNotBlank() && token.isNotBlank() && state.serverCheck != ServerCheck.Running,
        ) { Text(stringResource(R.string.settings_server_connect)) }
        state.serverCheck?.let { ServerAnswer(it) }
        if (settings.serverUrl.isNotBlank()) {
            SwitchRow(
                stringResource(R.string.settings_server_use),
                settings.dataMode == DataMode.SELF_HOSTED,
                { on ->
                    actions.onChange {
                        if (on) {
                            it.copy(dataMode = DataMode.SELF_HOSTED)
                        } else {
                            it.copy(
                                dataMode = DataMode.ON_DEVICE,
                                scanIntervalHours = maxOf(it.scanIntervalHours, Intervals[1]),
                            )
                        }
                    }
                },
                supporting = stringResource(R.string.settings_server_use_hint),
            )
        }
    }
}

@Composable
private fun ServerAnswer(check: ServerCheck) = when (check) {
    ServerCheck.Running -> LinearProgressIndicator(Modifier.fillMaxWidth())

    is ServerCheck.Failed -> Text(check.message, color = MaterialTheme.colorScheme.error)

    is ServerCheck.Connected -> Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Text(
            stringResource(R.string.settings_server_ok, check.health.version),
            color = MaterialTheme.colorScheme.tertiary,
        )
        check.health.sources.forEach { source ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(source.name, Modifier.weight(1f))
                Hint(if (source.enabled) source.trust else stringResource(R.string.settings_server_source_off))
                source.lastStatus?.let { RunStatusTag(it) }
            }
        }
    }
}

/** True for plain http to an address outside the home network or a VPN, where others could read the key. */
internal fun sendsKeyInTheOpen(url: String): Boolean {
    val address = url.trim()
    if (address.isEmpty() || address.startsWith("https://")) return false
    val host = address.removePrefix("http://").substringBefore('/').substringBefore(':')
    val parts = host.split('.').mapNotNull { it.toIntOrNull() }
    if (parts.size != IPV4_PARTS) return host.contains('.') && !host.endsWith(".local") && !host.endsWith(".ts.net")
    val (first, second) = parts
    val private =
        first == 10 || first == 127 || (first == 192 && second == 168) || (first == 172 && second in 16..31) ||
            (first == 100 && second in 64..127)
    return !private
}

private const val IPV4_PARTS = 4

@Composable
internal fun BaggageSection(settings: AppSettings, onChange: ((AppSettings) -> AppSettings) -> Unit) {
    SectionCard(stringResource(R.string.settings_baggage)) {
        Hint(stringResource(R.string.settings_baggage_hint))
        settings.baggageRoundTripPln.forEach { (airline, fee) ->
            PriceField(Places.airline(airline), fee, { typed ->
                onChange { it.copy(baggageRoundTripPln = it.baggageRoundTripPln + (airline to (typed ?: 0.0))) }
            })
        }
        Hint(stringResource(R.string.settings_club_hint))
        settings.clubDiscountPln.forEach { (airline, discount) ->
            PriceField(stringResource(R.string.settings_club, Places.airline(airline)), discount, { typed ->
                onChange { it.copy(clubDiscountPln = it.clubDiscountPln + (airline to (typed ?: 0.0))) }
            })
        }
    }
}

@Composable
internal fun RulesSection(result: BackupResult?, actions: SettingsActions) {
    SectionCard(stringResource(R.string.settings_rules)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            OutlinedButton(onClick = actions.onExport) { Text(stringResource(R.string.settings_export)) }
            OutlinedButton(onClick = actions.onImport) { Text(stringResource(R.string.settings_import)) }
        }
        when (result) {
            null -> Hint(stringResource(R.string.settings_rules_hint))

            BackupResult.Exported -> Text(stringResource(R.string.settings_exported))

            is BackupResult.Imported -> Text(
                pluralStringResource(R.plurals.settings_imported, result.added, result.added),
            )

            BackupResult.Failed -> Text(
                stringResource(R.string.settings_backup_failed),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
internal fun AboutSection(state: SettingsUiState, actions: SettingsActions) {
    SectionCard(stringResource(R.string.settings_about)) {
        SwitchRow(
            stringResource(R.string.settings_dynamic_color),
            state.settings.dynamicColor,
            { on -> actions.onChange { it.copy(dynamicColor = on) } },
        )
        Text(stringResource(R.string.settings_version, state.version))
        Hint(stringResource(R.string.settings_obtainium_hint))
        OutlinedButton(onClick = actions.onObtainium) { Text(stringResource(R.string.settings_obtainium)) }
    }
}
