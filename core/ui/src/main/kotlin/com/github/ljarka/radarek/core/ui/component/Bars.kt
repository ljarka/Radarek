package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val TabsHeight = 46.dp
private val BarHeight = 66.dp
private val BarMargin = 12.dp
private val BarPadding = 5.dp
private val BarShadow = 8.dp

/** Space that the [FloatingTabBar] takes above the system bar. */
val FloatingTabBarSpace: Dp = BarHeight + BarMargin * 2

/** How much of the bottom the floating bar covers. A scrolling screen ends its content with this much space. */
val LocalBottomBarSpace = compositionLocalOf { 0.dp }

/** Two or three views of one screen. */
@Composable
fun PillTabs(labels: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxWidth().height(TabsHeight),
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = hairline(),
) {
    Row(Modifier.padding(Dimens.SpaceXs).selectableGroup()) {
        labels.forEachIndexed { index, label ->
            PillTab(index == selected, { onSelect(index) }) { ink ->
                Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
            }
        }
    }
}

/** One place of the [FloatingTabBar]. */
data class BarItem(val label: String, val icon: Painter)

/** The bar at the bottom of the main screens, floating over their content. */
@Composable
fun FloatingTabBar(items: List<BarItem>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) =
    Surface(
        modifier.padding(horizontal = Dimens.SpaceM, vertical = BarMargin).fillMaxWidth().height(BarHeight),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = hairline(),
        shadowElevation = BarShadow,
    ) {
        Row(Modifier.padding(BarPadding).selectableGroup()) {
            items.forEachIndexed { index, item ->
                PillTab(index == selected, { onSelect(index) }) { ink ->
                    Icon(item.icon, contentDescription = null, tint = ink)
                    Text(item.label, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1)
                }
            }
        }
    }

@Composable
private fun RowScope.PillTab(selected: Boolean, onClick: () -> Unit, content: @Composable (Color) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            content(if (selected) colors.onSecondaryContainer else colors.onSurfaceVariant)
        }
    }
}
