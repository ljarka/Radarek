package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import com.github.ljarka.radarek.core.ui.theme.LocalTileColors
import java.time.Instant

private val StopSize = 44.dp
private val StopIcon = 22.dp
private val CrossSize = 22.dp
private val CrossIcon = 16.dp
private val LineWidth = 3.dp
private val StripHeight = 36.dp

/** Whether the phone has internet, for what fetches by itself, like the big map. */
val LocalOnline = staticCompositionLocalOf { true }

/** Space that the [OfflineStrip] takes above the bar. */
val OfflineStripSpace: Dp = StripHeight + Dimens.SpaceS

/** Over every tab while the phone has no internet. */
@Composable
fun OfflineStrip(modifier: Modifier = Modifier) = Surface(
    modifier.height(StripHeight),
    shape = CircleShape,
    color = MaterialTheme.colorScheme.inverseSurface,
    contentColor = MaterialTheme.colorScheme.inverseOnSurface,
) {
    Row(
        Modifier.padding(horizontal = Dimens.SpaceM),
        horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_offline), contentDescription = null, Modifier.size(StopIcon))
        Text(stringResource(R.string.connection_strip), style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * Instead of results that could not be fetched: shows where on the way to the prices the connection breaks.
 * Never for an empty answer. [asking] while the way is being checked again, [stays] for prices of places to stay.
 */
@Composable
fun ConnectionCard(
    broken: BrokenConnection,
    modifier: Modifier = Modifier,
    asking: Boolean = false,
    stays: Boolean = false,
    onRetry: (() -> Unit)? = null,
) = SoftCard(modifier) {
    Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Way(broken, stays, Modifier.padding(vertical = Dimens.SpaceS))
        Text(stringResource(broken.problem.title()), style = MaterialTheme.typography.headlineSmall)
        Text(
            broken.explanation(),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onRetry != null) {
            broken.problem.recovery()?.let {
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
            Button(onRetry, enabled = !asking) {
                Text(stringResource(if (asking) R.string.connection_asking else R.string.connection_retry))
            }
        }
    }
}

/** The same in short, over results that are still worth showing; [earlier] or [failedAt] says from when they are. */
@Composable
fun ConnectionNotice(
    broken: BrokenConnection,
    earlier: Instant?,
    modifier: Modifier = Modifier,
    failedAt: Instant? = null,
    asking: Boolean = false,
    onRetry: (() -> Unit)? = null,
) {
    val colors = LocalTileColors.current
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = colors.background,
        contentColor = colors.ink,
    ) {
        Row(
            Modifier.padding(start = Dimens.SpaceM, top = Dimens.SpaceS, end = Dimens.SpaceXs, bottom = Dimens.SpaceS),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_offline), contentDescription = null)
            Column(Modifier.weight(1f).padding(Dimens.SpaceXs)) {
                Text(stringResource(broken.problem.title()), style = MaterialTheme.typography.titleMedium)
                val age = when {
                    earlier != null -> stringResource(R.string.connection_earlier, momentText(earlier))
                    failedAt != null -> stringResource(R.string.connection_last_check, momentText(failedAt))
                    else -> null
                }
                if (age != null) {
                    Text(
                        age,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (onRetry != null) {
                TextButton(onRetry, enabled = !asking) {
                    Text(
                        stringResource(if (asking) R.string.connection_asking else R.string.connection_retry_short),
                        color = colors.ink,
                    )
                }
            }
        }
    }
}

private enum class WayPoint(val label: Int, val icon: Int) {
    PHONE(R.string.connection_phone, R.drawable.ic_phone),
    INTERNET(R.string.connection_internet, R.drawable.ic_internet),
    SERVER(R.string.connection_server, R.drawable.ic_server),
    PRICES(R.string.connection_prices, R.drawable.ic_takeoff),
    STAY_PRICES(R.string.connection_stay_prices, R.drawable.ic_bed),
}

/** The first stop that cannot be reached, or that is itself out of order. */
private fun ConnectionProblem.lost(): WayPoint = when (this) {
    ConnectionProblem.NO_INTERNET -> WayPoint.INTERNET

    ConnectionProblem.SERVER_SILENT,
    ConnectionProblem.SERVER_REFUSES_KEY,
    ConnectionProblem.SERVER_FAILED,
    -> WayPoint.SERVER

    ConnectionProblem.SOURCES_SILENT -> WayPoint.PRICES
}

/** Phone, internet, server, airlines: green as far as it works, crossed out where it stops. */
@Composable
private fun Way(broken: BrokenConnection, stays: Boolean, modifier: Modifier) {
    val prices = if (stays) WayPoint.STAY_PRICES else WayPoint.PRICES
    val stops = listOfNotNull(
        WayPoint.PHONE,
        WayPoint.INTERNET,
        WayPoint.SERVER.takeIf { broken.throughServer },
        prices,
    )
    val lost = broken.problem.lost()
    // The title says the same in words.
    Row(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        stops.forEach { stop ->
            if (stop != stops.first()) Line(stop < lost, stop == lost, Modifier.weight(1f))
            WayPointMark(stop, reached = stop < lost)
        }
    }
}

@Composable
private fun WayPointMark(stop: WayPoint, reached: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(StopSize)
                .background(if (reached) colors.tertiaryContainer else colors.surfaceContainerHighest, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(stop.icon),
                contentDescription = null,
                Modifier.size(StopIcon),
                tint = if (reached) colors.onTertiaryContainer else colors.onSurfaceVariant,
            )
        }
        Text(
            stringResource(stop.label),
            Modifier.padding(top = Dimens.SpaceXs),
            style = MaterialTheme.typography.labelMedium,
            color = if (reached) colors.onSurface else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun Line(works: Boolean, broken: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val color = when {
        works -> colors.tertiary
        broken -> colors.error
        else -> colors.outline
    }
    Box(modifier.height(StopSize), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(LineWidth).padding(horizontal = Dimens.SpaceXs)) {
            val width = LineWidth.toPx()
            drawLine(
                color,
                Offset(0f, center.y),
                Offset(size.width, center.y),
                width,
                StrokeCap.Round,
                PathEffect.dashPathEffect(floatArrayOf(width, width * 2)).takeUnless { works },
            )
        }
        if (broken) {
            Box(Modifier.size(CrossSize).background(colors.error, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, contentDescription = null, Modifier.size(CrossIcon), tint = colors.onError)
            }
        }
    }
}

private fun ConnectionProblem.title(): Int = when (this) {
    ConnectionProblem.NO_INTERNET -> R.string.connection_no_internet
    ConnectionProblem.SERVER_SILENT -> R.string.connection_server_silent
    ConnectionProblem.SERVER_REFUSES_KEY -> R.string.connection_server_refuses
    ConnectionProblem.SERVER_FAILED -> R.string.connection_server_failed
    ConnectionProblem.SOURCES_SILENT -> R.string.connection_sources_silent
}

@Composable
private fun BrokenConnection.explanation(): String = when (problem) {
    ConnectionProblem.NO_INTERNET -> stringResource(R.string.connection_no_internet_hint)

    ConnectionProblem.SERVER_REFUSES_KEY -> stringResource(R.string.connection_server_refuses_hint)

    ConnectionProblem.SOURCES_SILENT -> stringResource(R.string.connection_sources_silent_hint)

    ConnectionProblem.SERVER_SILENT, ConnectionProblem.SERVER_FAILED ->
        detail ?: stringResource(R.string.connection_server_hint)
}

/** What happens by itself; null when the user has to do something. */
private fun ConnectionProblem.recovery(): Int? = when (this) {
    ConnectionProblem.NO_INTERNET -> R.string.connection_recovery_internet
    ConnectionProblem.SERVER_SILENT, ConnectionProblem.SERVER_FAILED -> R.string.connection_recovery_server
    ConnectionProblem.SERVER_REFUSES_KEY, ConnectionProblem.SOURCES_SILENT -> null
}
