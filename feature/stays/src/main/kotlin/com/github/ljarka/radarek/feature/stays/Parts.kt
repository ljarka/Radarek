package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StaySourceState
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.ConnectionCard
import com.github.ljarka.radarek.core.ui.component.DateTile
import com.github.ljarka.radarek.core.ui.component.GlassButton
import com.github.ljarka.radarek.core.ui.component.LocalBottomBarSpace
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.StarButton
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens

private val PhotoHeight = 158.dp
internal val CardGap = 12.dp
internal const val GLASS = 0.86f

/** How much of the bottom is under the bars. */
@Composable
internal fun coveredBottom(): Dp =
    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalBottomBarSpace.current

@Composable
internal fun Muted(text: String, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE) = Text(
    text,
    modifier,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
internal fun Good(text: String, modifier: Modifier = Modifier) = Text(
    text,
    modifier,
    style = MaterialTheme.typography.bodyMedium,
    fontWeight = FontWeight.Medium,
    color = MaterialTheme.colorScheme.tertiary,
)

@Composable
internal fun PerNight(price: Double, modifier: Modifier = Modifier) =
    Column(modifier, horizontalAlignment = Alignment.End) {
        Text(
            priceText(price),
            style = MaterialTheme.typography.headlineSmall,
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
        )
        Muted(stringResource(R.string.stays_per_night))
    }

@Composable
internal fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) = GlassButton(
    rememberVectorPainter(Icons.AutoMirrored.Filled.ArrowBack),
    stringResource(CoreR.string.back),
    onBack,
    modifier,
)

/** A star on glass, readable over any photo. */
@Composable
internal fun GlassStar(starred: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = Surface(
    modifier,
    shape = CircleShape,
    color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = GLASS),
) { StarButton(starred, onToggle) }

/** One place with its photo. Without [onToggleStar] it cannot be watched from here. [withDates] where the places of a list have different dates. */
@Composable
internal fun StayCard(
    stay: Stay,
    starred: Boolean,
    onToggleStar: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    withDates: Boolean = false,
) = SoftCard(modifier, onClick) {
    Column {
        Box {
            StayPhoto(stay.photo, Modifier.fillMaxWidth().height(PhotoHeight))
            if (onToggleStar != null) {
                GlassStar(starred, onToggleStar, Modifier.align(Alignment.TopEnd).padding(Dimens.SpaceS))
            }
        }
        Row(
            Modifier.padding(Dimens.SpaceM),
            horizontalArrangement = Arrangement.spacedBy(CardGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (withDates) DateTile(stay.checkIn, stay.checkOut)
            Column(Modifier.weight(1f)) {
                Text(
                    stay.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Muted(stay.placeText())
                stay.reasonText()?.let { Good(it) }
            }
            stay.perNight?.let { PerNight(it) }
        }
    }
}

/** One place in a list of dates, without a photo. */
@Composable
internal fun StayRow(stay: Stay, starred: Boolean, onToggleStar: () -> Unit, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = Dimens.SpaceXs),
    horizontalArrangement = Arrangement.spacedBy(CardGap),
    verticalAlignment = Alignment.CenterVertically,
) {
    DateTile(stay.checkIn, stay.checkOut)
    Column(Modifier.weight(1f)) {
        Text(
            stay.name,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Muted(stay.placeText(short = true), maxLines = 2)
    }
    stay.perNight?.let {
        Text(priceText(it), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
    StarButton(starred, onToggleStar)
}

/** Says plainly that the source of prices gives none, or that [standIn] does it instead; nothing when it works. */
@Composable
internal fun SourceNotice(source: StaySourceState?, modifier: Modifier = Modifier, standIn: StaySourceState? = null) {
    if (source == null || !source.status.isFailure) return
    val (title, trouble) = when (source.status) {
        RunStatus.BLOCKED_403 -> R.string.stays_blocked to R.string.stays_blocked_hint
        RunStatus.RATE_LIMITED_429 -> R.string.stays_limited to R.string.stays_limited_hint
        else -> R.string.stays_source_silent to R.string.stays_source_silent_hint
    }
    val hint = if (standIn == null) stringResource(trouble) else stringResource(R.string.stays_stand_in, standIn.name)
    SoftCard(modifier) {
        Row(Modifier.padding(Dimens.SpaceM), horizontalArrangement = Arrangement.spacedBy(CardGap)) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs)) {
                Text(stringResource(title, source.name), style = MaterialTheme.typography.titleMedium)
                Muted(hint)
            }
        }
    }
}

/** Instead of prices: why there are none and what to do. Nothing for an answer that was found. */
@Composable
internal fun NoStays(reply: StayReply<*>, asking: Boolean, onRetry: () -> Unit, onOpenSettings: () -> Unit) {
    when (reply) {
        is StayReply.Found -> Unit

        StayReply.NoServer -> Explained(R.string.stays_no_server, R.string.stays_no_server_hint) {
            Button(onOpenSettings) { Text(stringResource(R.string.stays_connect)) }
        }

        StayReply.OldServer -> Explained(R.string.stays_old_server, R.string.stays_old_server_hint) { Retry(onRetry) }

        StayReply.Off -> Explained(R.string.stays_off, R.string.stays_off_hint) { Retry(onRetry) }

        StayReply.TooLong -> Explained(R.string.stays_too_long, R.string.stays_too_long_hint) { Retry(onRetry) }

        is StayReply.Failed -> ConnectionCard(reply.broken, asking = asking, stays = true, onRetry = onRetry)
    }
}

@Composable
private fun Retry(onRetry: () -> Unit) = Button(onRetry) { Text(stringResource(R.string.stays_retry)) }

@Composable
internal fun Explained(title: Int, hint: Int, action: @Composable () -> Unit = {}) = Column(
    Modifier.padding(Dimens.SpaceS),
    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS),
) {
    Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
    Text(
        stringResource(hint),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    action()
}
