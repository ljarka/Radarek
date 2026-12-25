package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.github.ljarka.radarek.core.model.HourRange
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.hoursText
import com.github.ljarka.radarek.core.ui.format.weekdayName
import com.github.ljarka.radarek.core.ui.format.weekdayText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.DayOfWeek
import kotlin.math.roundToInt

/** A titled card that groups related controls. */
@Composable
fun SectionCard(
    title: String?,
    modifier: Modifier = Modifier,
    end: RouteEnd? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
            if (title != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (end != null) RouteEndIcon(end)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                }
            }
            content()
        }
    }
}

/** A plane taking off or landing, in the color of that end of the trip. */
@Composable
private fun RouteEndIcon(end: RouteEnd) = Icon(
    painterResource(end.icon),
    contentDescription = null,
    tint = end.color(),
    modifier = Modifier.size(Dimens.SpaceL),
)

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
        Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
            DayOfWeek.entries.forEach { day ->
                DayToggle(day, day in selected, Modifier.weight(1f)) {
                    onChange(if (day in selected) selected - day else selected + day)
                }
            }
        }
    }
}

/** Narrow enough for the whole week to fit in one row. */
@Composable
private fun DayToggle(day: DayOfWeek, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val name = weekdayName(day)
    Surface(
        checked = selected,
        onCheckedChange = { onClick() },
        modifier = modifier.semantics { contentDescription = name },
        shape = MaterialTheme.shapes.small,
        color = if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        border = if (selected) null else BorderStroke(Dimens.Hairline, colors.outlineVariant),
    ) {
        Text(
            weekdayText(day),
            Modifier.padding(vertical = Dimens.SpaceS),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Hours of departure as a range on one day. */
@Composable
fun HoursSlider(label: String, hours: HourRange, onChange: (HourRange) -> Unit, modifier: Modifier = Modifier) {
    val shown = if (hours.isAny) stringResource(R.string.any_hour) else hoursText(hours)
    Column(modifier) {
        Text(
            "$label: $shown",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        RangeSlider(
            value = hours.from.toFloat()..hours.to.toFloat(),
            onValueChange = {
                val picked = HourRange(it.start.roundToInt(), it.endInclusive.roundToInt())
                if (picked.isValid) onChange(picked)
            },
            valueRange = 0f..HourRange.DAY.toFloat(),
            modifier = Modifier.semantics { contentDescription = "$label: $shown" },
        )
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
