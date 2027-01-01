package com.github.ljarka.radarek.feature.stays

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import com.github.ljarka.radarek.core.model.WatchedStay
import com.github.ljarka.radarek.core.ui.component.MessageState
import com.github.ljarka.radarek.core.ui.component.PriceField
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.format.momentText
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.LocalDate

private val ThumbSize = 72.dp

/** Null for a region, which is watched for every coming weekend. */
internal fun StayWatch.party(): StayParty? = checkIn?.let { StayParty(it, nights, adults, children) }

@Composable
internal fun WatchedTab(state: StaysUiState, links: StaysLinks, actions: StaysActions) {
    val covered = coveredBottom()
    val watches = state.watched.watches.sortedWith(compareBy<StayWatch> { it.kind }.thenBy { it.checkIn })
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    if (watches.isEmpty()) {
        MessageState(
            stringResource(R.string.stays_watched_none),
            Modifier.padding(bottom = covered),
            stringResource(R.string.stays_watched_none_hint),
        )
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = Dimens.SpaceM, end = Dimens.SpaceM, bottom = covered + Dimens.SpaceM),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        if (state.watched.source?.status?.isFailure == true) item { SourceNotice(state.watched.source) }
        items(watches, key = { it.id }) { watch ->
            WatchCard(
                watch,
                state.watched.known[watch.id],
                state.today,
                onOpen = {
                    val place = watch.placeId
                    val party = watch.party()
                    if (place != null && party != null) links.onOpenStay(place, party)
                    watch.area?.takeIf { watch.kind == StayWatchKind.AREA }?.let(links.onOpenArea)
                },
                onEdit = { editing = watch.id },
                onRemove = { actions.onRemoveWatch(watch) },
            )
        }
    }
    watches.find { it.id == editing }?.let { watch ->
        LimitSheet(watch, actions.onSaveWatch) { editing = null }
    }
}

@Composable
private fun WatchCard(
    watch: StayWatch,
    known: WatchedStay?,
    today: LocalDate,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit,
) = SoftCard(onClick = onOpen) {
    val over = watch.isOver(today)
    val stay = known?.stay
    Column(Modifier.padding(start = Dimens.SpaceM, top = Dimens.SpaceM, end = Dimens.SpaceM, bottom = Dimens.SpaceXs)) {
        Row(horizontalArrangement = Arrangement.spacedBy(CardGap), verticalAlignment = Alignment.CenterVertically) {
            if (watch.kind == StayWatchKind.PLACE) {
                StayPhoto(watch.photo, Modifier.size(ThumbSize).clip(MaterialTheme.shapes.medium))
            } else {
                Icon(Icons.Filled.Place, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    watch.name,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Muted(
                    watch.party()?.let { "${rangeText(it)}, ${peopleText(it.people)}" }
                        ?: stringResource(R.string.stays_every_weekend),
                )
                when {
                    over -> Muted(stringResource(R.string.stays_over))
                    stay == null -> Muted(stringResource(R.string.stays_not_checked))
                    watch.kind == StayWatchKind.AREA -> Muted("${stay.name}, ${rangeText(stay.checkIn, stay.checkOut)}")
                }
                if (!over && stay != null && known != null) Change(watch, stay, known)
            }
            if (!over) stay?.perNight?.let { PerNight(it) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Muted(
                known?.checkedAt?.let { stringResource(R.string.stays_checked_at, momentText(it)) }.orEmpty(),
                Modifier.weight(1f),
                maxLines = 1,
            )
            if (!over) {
                TextButton(onEdit) {
                    Text(
                        watch.maxPerNight?.let { stringResource(R.string.stays_tell_up_to, priceText(it)) }
                            ?: stringResource(R.string.stays_set_limit),
                    )
                }
            }
            TextButton(onRemove) { Text(stringResource(R.string.stays_remove_watch)) }
        }
    }
}

/** How the price moved since the server began to look at this place; regions have a different place every time. */
@Composable
private fun Change(watch: StayWatch, stay: Stay, known: WatchedStay) {
    val now = stay.perNight ?: return Muted(stringResource(R.string.stays_nothing_free))
    val first = known.history.firstOrNull()?.price
    if (watch.kind == StayWatchKind.AREA || first == null || known.history.size < 2) return
    when {
        now <= first - 1 -> Good(stringResource(R.string.stays_cheaper_since, priceText(first - now)))
        now >= first + 1 -> Muted(stringResource(R.string.stays_dearer_since, priceText(now - first)))
        else -> Muted(stringResource(R.string.stays_same_since))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LimitSheet(watch: StayWatch, onSave: (StayWatch) -> Unit, onClose: () -> Unit) = ModalBottomSheet(onClose) {
    var limit by rememberSaveable { mutableStateOf(watch.maxPerNight) }
    Column(
        Modifier.navigationBarsPadding().imePadding().padding(
            horizontal = Dimens.SpaceL,
        ).padding(bottom = Dimens.SpaceL),
        verticalArrangement = Arrangement.spacedBy(Dimens.SpaceM),
    ) {
        Text(watch.name, style = MaterialTheme.typography.headlineSmall)
        PriceField(
            stringResource(R.string.stays_limit),
            limit,
            { limit = it },
            supporting = stringResource(R.string.stays_limit_hint),
        )
        Button(
            {
                onSave(watch.copy(maxPerNight = limit?.takeIf { it > 0 }))
                onClose()
            },
            Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.stays_save)) }
    }
}
