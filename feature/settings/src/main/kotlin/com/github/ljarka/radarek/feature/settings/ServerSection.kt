package com.github.ljarka.radarek.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.sources.ServerSource
import com.github.ljarka.radarek.core.ui.component.ConnectionCard
import com.github.ljarka.radarek.core.ui.component.SectionCard
import com.github.ljarka.radarek.core.ui.component.SwitchRow
import com.github.ljarka.radarek.core.ui.theme.Dimens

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
                settings.serverOn,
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

    is ServerCheck.Failed -> ConnectionCard(check.broken)

    is ServerCheck.Connected -> Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
        Text(
            stringResource(R.string.settings_server_ok, check.health.version),
            color = MaterialTheme.colorScheme.tertiary,
        )
        check.health.sources.forEach { source ->
            ServerSourceItem(source)
        }
    }
}

@Composable
private fun ServerSourceItem(source: ServerSource) {
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            Text(source.name, Modifier.weight(1f))
            Text(
                stringResource(source.state()),
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    !source.enabled || source.lastStatus == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    source.lastStatus?.isFailure == true -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.tertiary
                },
            )
        }
        source.role()?.let { Hint(stringResource(it)) }
    }
}

/** What the server uses the source for; null for one that this version of the app does not know. */
private fun ServerSource.role(): Int? = when (id) {
    "ryanair" -> R.string.settings_role_ryanair
    "aviasales" -> R.string.settings_role_aviasales
    "ignav" -> R.string.settings_role_ignav
    "wizzair" -> R.string.settings_role_wizzair
    else -> null
}

private fun ServerSource.state(): Int = when {
    // These two are off exactly when the server has no key for them.
    !enabled && id in setOf("aviasales", "ignav") -> R.string.settings_state_no_key

    !enabled -> R.string.settings_state_off

    else -> when (lastStatus) {
        null, RunStatus.STILL_SEARCHING -> R.string.settings_state_not_asked
        RunStatus.OK -> R.string.settings_state_ok
        RunStatus.EMPTY -> R.string.settings_state_empty
        RunStatus.BLOCKED_403 -> R.string.settings_state_blocked
        RunStatus.RATE_LIMITED_429 -> R.string.settings_state_limited
        RunStatus.NETWORK_ERROR -> R.string.settings_state_network
        RunStatus.PARSE_ERROR -> R.string.settings_state_parse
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
