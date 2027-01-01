package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val DotSize = 9.dp
private val DotInset = 9.dp

/** The top of a whole section, such as flights: its question, the bell with its alerts, and its views. */
@Composable
fun SectionHeader(
    title: String,
    tabs: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onBell: () -> Unit,
    modifier: Modifier = Modifier,
    unread: Int = 0,
) = Column(modifier.statusBarsPadding()) {
    Row(
        Modifier.fillMaxWidth().padding(
            start = Dimens.SpaceM + Dimens.SpaceXs,
            top = Dimens.SpaceM,
            end = Dimens.SpaceM,
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
        Box {
            val alerts = stringResource(R.string.header_alerts)
            val label = if (unread == 0) alerts else pluralStringResource(R.plurals.header_unread, unread, unread)
            GlassButton(rememberVectorPainter(Icons.Filled.Notifications), label, onBell)
            if (unread > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(-DotInset, DotInset).size(DotSize)
                        .background(MaterialTheme.colorScheme.secondary, CircleShape),
                )
            }
        }
    }
    PillTabs(
        tabs,
        selected,
        onSelect,
        Modifier.padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceM - Dimens.SpaceXs),
    )
}
