package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.datesText
import com.github.ljarka.radarek.core.ui.format.daysOfMonthText
import com.github.ljarka.radarek.core.ui.format.monthsText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import com.github.ljarka.radarek.core.ui.theme.LocalTileColors
import java.time.LocalDate

private val GlassSize = 44.dp
private val GlassIconPadding = 11.dp
private val TileWidth = 68.dp
private val TilePadding = 6.dp
private const val GLASS = 0.86f

/** The soft card of the whole app: no shadow, a hairline around it. */
@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val color = MaterialTheme.colorScheme.surfaceContainerLow
    val shape = MaterialTheme.shapes.large
    if (onClick == null) {
        Surface(modifier.fillMaxWidth(), shape, color, border = hairline(), content = content)
    } else {
        Surface(onClick, modifier.fillMaxWidth(), shape = shape, color = color, border = hairline(), content = content)
    }
}

@Composable
internal fun hairline() = BorderStroke(Dimens.Hairline, MaterialTheme.colorScheme.outlineVariant)

/** The title of a tab, or with [onBack] of a screen over it: large, on the bare background. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageTopBar(
    title: String,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) = TopAppBar(
    title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
    modifier = modifier,
    navigationIcon = {
        if (onBack != null) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
        }
    },
    colors = TopAppBarDefaults.topAppBarColors(
        containerColor = MaterialTheme.colorScheme.background,
        scrolledContainerColor = MaterialTheme.colorScheme.background,
    ),
    actions = actions,
)

/** A round button that floats over a map. */
@Composable
fun GlassButton(icon: Painter, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Surface(
    onClick = onClick,
    modifier = modifier.size(GlassSize),
    shape = CircleShape,
    color = glass(),
    border = hairline(),
) { Icon(icon, label, Modifier.padding(GlassIconPadding)) }

/** Like [GlassButton], with words. */
@Composable
fun GlassPill(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Surface(
    onClick = onClick,
    modifier = modifier.height(GlassSize),
    shape = CircleShape,
    color = glass(),
    border = hairline(),
) {
    Row(
        Modifier.padding(horizontal = Dimens.SpaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
internal fun glass(): Color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = GLASS)

/** The dates of a trip in a warm square, the first thing to look for in a list. */
@Composable
fun DateTile(depart: LocalDate, back: LocalDate?, modifier: Modifier = Modifier) {
    val tile = LocalTileColors.current
    val spoken = datesText(depart, back)
    Surface(
        modifier.clearAndSetSemantics { contentDescription = spoken },
        shape = MaterialTheme.shapes.small,
        color = tile.background,
        contentColor = tile.ink,
    ) {
        Column(
            Modifier.width(TileWidth).padding(vertical = TilePadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                daysOfMonthText(depart, back),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(monthsText(depart, back), style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}
