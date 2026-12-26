package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SourceTrust
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.theme.Dimens
import com.github.ljarka.radarek.core.ui.theme.LocalTileColors

enum class TagTone { NEUTRAL, GOOD, WARNING, BAD }

@Composable
fun Tag(text: String, tone: TagTone = TagTone.NEUTRAL, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (background, content) = when (tone) {
        TagTone.NEUTRAL -> colors.surfaceContainerHighest to colors.onSurfaceVariant
        TagTone.GOOD -> colors.tertiaryContainer to colors.onTertiaryContainer
        TagTone.WARNING -> LocalTileColors.current.background to LocalTileColors.current.ink
        TagTone.BAD -> colors.errorContainer to colors.onErrorContainer
    }
    Surface(modifier, shape = MaterialTheme.shapes.small, color = background, contentColor = content) {
        Text(
            text,
            Modifier.padding(horizontal = Dimens.SpaceS, vertical = Dimens.SpaceXs),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** How far a source can be trusted, in its technical name, as agreed for this project. */
@Composable
fun TrustTag(trust: SourceTrust) = Tag(
    trust.name,
    when (trust) {
        SourceTrust.VERIFIED -> TagTone.GOOD
        SourceTrust.EXPERIMENTAL, SourceTrust.TEST_DATA -> TagTone.WARNING
        SourceTrust.DEEP_LINK_ONLY -> TagTone.NEUTRAL
    },
)

@Composable
fun RunStatusTag(status: RunStatus) = Tag(
    stringResource(
        when (status) {
            RunStatus.OK -> R.string.run_ok
            RunStatus.EMPTY -> R.string.run_empty
            RunStatus.BLOCKED_403 -> R.string.run_blocked
            RunStatus.RATE_LIMITED_429 -> R.string.run_rate_limited
            RunStatus.NETWORK_ERROR -> R.string.run_network
            RunStatus.PARSE_ERROR -> R.string.run_parse
            RunStatus.STILL_SEARCHING -> R.string.run_still_searching
        },
    ),
    when {
        status == RunStatus.OK -> TagTone.GOOD

        status.isFailure -> TagTone.BAD

        // No flights is an answer, not a problem.
        status == RunStatus.EMPTY -> TagTone.NEUTRAL

        else -> TagTone.WARNING
    },
)

/** On every screen with prices while test data is on, so that nobody books an invented flight. */
@Composable
fun TestDataBanner(modifier: Modifier = Modifier) {
    val colors = LocalTileColors.current
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = colors.background,
        contentColor = colors.ink,
    ) {
        Row(
            Modifier.padding(Dimens.SpaceM),
            horizontalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null)
            Text(stringResource(R.string.test_data_banner), style = MaterialTheme.typography.bodyMedium)
        }
    }
}
