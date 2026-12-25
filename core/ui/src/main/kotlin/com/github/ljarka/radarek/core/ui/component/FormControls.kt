package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.weekdayText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.DayOfWeek

/** A titled card that groups related controls. */
@Composable
fun SectionCard(title: String?, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            if (title != null) Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** Chosen airports as removable chips, with [suggestions] to add and a box for any other code. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AirportPicker(
    selected: List<String>,
    suggestions: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
) {
    var adding by rememberSaveable { mutableStateOf(false) }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        leading()
        selected.forEach { code ->
            InputChip(
                selected = true,
                onClick = { onChange(selected - code) },
                label = { Text(airportLabel(code)) },
                trailingIcon = { Icon(Icons.Filled.Close, stringResource(R.string.remove_airport, Places.city(code))) },
            )
        }
        suggestions.filterNot(selected::contains).forEach { code ->
            FilterChip(selected = false, onClick = { onChange(selected + code) }, label = { Text(airportLabel(code)) })
        }
        AssistChip(
            onClick = { adding = true },
            label = { Text(stringResource(R.string.add_airport)) },
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
        )
    }
    if (adding) {
        AirportDialog(
            onAdd = { codes ->
                onChange((selected + codes).distinct())
                adding = false
            },
            onDismiss = { adding = false },
        )
    }
}

private fun airportLabel(code: String): String = Places.city(code).let { if (it == code) code else "$it ($code)" }

@Composable
private fun AirportDialog(onAdd: (List<String>) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val parts = text.split(' ', ',', ';').filter { it.isNotBlank() }
    val codes = parts.mapNotNull(Places::airportCode)
    val valid = parts.isNotEmpty() && codes.size == parts.size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_airport_title)) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.airport_codes)) },
                supportingText = { Text(stringResource(R.string.airport_codes_hint)) },
                isError = parts.any { it.length >= CODE_LENGTH } && !valid,
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { if (valid) onAdd(codes) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onAdd(codes) }, enabled = valid) { Text(stringResource(R.string.add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WeekdayPicker(
    label: String,
    selected: Set<DayOfWeek>,
    onChange: (Set<DayOfWeek>) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        val hint = if (selected.isEmpty()) stringResource(R.string.any_day) else ""
        Text(
            listOf(label, hint).filter { it.isNotEmpty() }.joinToString(": "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
            DayOfWeek.entries.forEach { day ->
                ToggleChip(weekdayText(day), day in selected) {
                    onChange(
                        if (day in
                            selected
                        ) {
                            selected - day
                        } else {
                            selected + day
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun ToggleChip(label: String, selected: Boolean, onClick: () -> Unit) = FilterChip(
    selected = selected,
    onClick = onClick,
    label = { Text(label) },
    leadingIcon = if (selected) ({ Icon(Icons.Filled.Check, contentDescription = null) }) else null,
)

/** A whole row that acts as one switch. */
@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    Row(
        modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = Dimens.SpaceXs),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (supporting != null) {
                Text(
                    supporting,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A price in zloty. Reports null for an empty or unreadable value. */
@Composable
fun PriceField(
    label: String,
    value: Double?,
    onChange: (Double?) -> Unit,
    modifier: Modifier = Modifier,
    supporting: String? = null,
) {
    var text by rememberSaveable { mutableStateOf(value.asInput()) }
    val echoes = remember { PriceEchoes(value) }
    // The value may also change from outside, e.g. when a preset is loaded.
    if (echoes.isFromOutside(value, parsePrice(text))) text = value.asInput()
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            val kept = typed.filter { it.isDigit() || it == ',' || it == '.' }
            text = kept
            echoes.sent(parsePrice(kept))
            onChange(parsePrice(kept))
        },
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        suffix = { Text(stringResource(R.string.zloty)) },
        supportingText = supporting?.let { { Text(it) } },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
    )
}

/**
 * Tells a value set from outside from the field's own typing. What was typed comes back late when it
 * goes through storage, and must not overwrite the digits typed in the meantime.
 */
internal class PriceEchoes(private var known: Double?) {
    private val expected = mutableSetOf<Double>()

    /** An empty field may come back as nothing or as zero. */
    fun sent(value: Double?) {
        expected += value ?: 0.0
    }

    fun isFromOutside(value: Double?, typed: Double?): Boolean {
        val changed = value != known
        known = value
        if ((value ?: 0.0) == (typed ?: 0.0)) {
            expected.clear()
            return false
        }
        return changed && (value ?: 0.0) !in expected
    }
}

private fun parsePrice(text: String): Double? = text.replace(',', '.').toDoubleOrNull()

private fun Double?.asInput(): String = when {
    this == null -> ""
    this % 1.0 == 0.0 -> toInt().toString()
    else -> toString()
}

private const val CODE_LENGTH = 3
