package com.github.ljarka.radarek.feature.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.github.ljarka.radarek.core.ui.theme.Dimens

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DetailsTopBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) =
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.details_back))
            }
        },
        actions = actions,
    )

/** One number with its name. */
data class Stat(val label: String, val value: String)

/** Numbers in pairs, one row for every two. */
@Composable
internal fun StatGrid(stats: List<Stat>, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        stats.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
                pair.forEach { stat -> StatTile(stat, Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun StatTile(stat: Stat, modifier: Modifier) {
    Surface(modifier, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(Dimens.SpaceM)) {
            Text(
                stat.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stat.value,
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Default,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
