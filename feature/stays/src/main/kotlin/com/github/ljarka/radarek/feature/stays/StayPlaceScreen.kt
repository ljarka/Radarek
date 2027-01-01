package com.github.ljarka.radarek.feature.stays

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.StayReply
import com.github.ljarka.radarek.core.domain.PricePoint
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.SimilarStay
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayOffer
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.ui.R as CoreR
import com.github.ljarka.radarek.core.ui.component.ConnectionNotice
import com.github.ljarka.radarek.core.ui.component.DateTile
import com.github.ljarka.radarek.core.ui.component.LoadingState
import com.github.ljarka.radarek.core.ui.component.PriceChart
import com.github.ljarka.radarek.core.ui.component.SoftCard
import com.github.ljarka.radarek.core.ui.component.openAirlinePage
import com.github.ljarka.radarek.core.ui.format.priceText
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.LocalDate
import java.time.ZoneId

private val PhotoHeight = 250.dp
private val BarSpace = 84.dp
private val ButtonHeight = 52.dp
private const val NEEDED_DAYS = 14
private const val NOON = 12
private const val MAX_SIMILAR = 5

class StayPlaceActions(
    val onBack: () -> Unit = {},
    val onWatch: () -> Unit = {},
    val onOpenUrl: (String) -> Unit = {},
    val onOpenSimilar: (SimilarStay) -> Unit = {},
    val onRetry: () -> Unit = {},
    val onOpenSettings: () -> Unit = {},
)

@Composable
internal fun StayPlaceScreen(
    onBack: () -> Unit,
    onOpenStay: (String, StayParty) -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: StayPlaceViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    WithPhotos(viewModel.photos) {
        StayPlaceContent(
            state,
            StayPlaceActions(
                onBack = onBack,
                onWatch = {
                    val watch = state.watch
                    if (watch == null) {
                        state.watchable?.let { viewModel.watching.toggle(it, state.party) }
                    } else {
                        viewModel.watching.remove(watch)
                    }
                },
                onOpenUrl = context::openAirlinePage,
                onOpenSimilar = { onOpenStay(it.id, state.party) },
                onRetry = viewModel::refresh,
                onOpenSettings = onOpenSettings,
            ),
        )
    }
}

/** One place for one party: its price now, over time and next to similar places. */
@Composable
fun StayPlaceContent(state: StayPlaceUiState, actions: StayPlaceActions, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxSize(),
    color = MaterialTheme.colorScheme.background,
) {
    val stay = state.stay
    val details = state.details
    Box {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(bottom = coveredBottom() + BarSpace),
            verticalArrangement = Arrangement.spacedBy(CardGap),
        ) {
            StayPhotosPager(details?.photos.orEmpty().ifEmpty { listOfNotNull(stay?.photo) })
            Column(
                Modifier.padding(horizontal = Dimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(CardGap),
            ) {
                if (stay != null) PlaceTitle(stay)
                val reply = state.reply
                when {
                    reply is StayReply.Failed && stay != null ->
                        ConnectionNotice(reply.broken, null, asking = state.asking, onRetry = actions.onRetry)

                    reply != null && reply !is StayReply.Found ->
                        NoStays(reply, state.asking, actions.onRetry, actions.onOpenSettings)

                    reply == null && stay == null -> LoadingState(Modifier.height(PhotoHeight))
                }
                details?.let { SourceNotice(it.source) }
                if (stay != null) PriceNow(stay, state, checking = reply == null)
                if (details != null) {
                    val twin = details.twin
                    if (details.offers.size > 1) {
                        Offers(stringResource(R.string.stays_offers), details.offers, actions.onOpenUrl)
                    }
                    if (twin != null && twin.offers.isNotEmpty()) {
                        Offers(
                            stringResource(R.string.stays_offers_twin),
                            twin.offers,
                            actions.onOpenUrl,
                            stringResource(R.string.stays_price_source, twin.source.name),
                        )
                    }
                    PlaceHistory(details)
                    if (stay != null) Nearby(stay, details, actions.onOpenSimilar)
                }
                // Without an offer to open this button is at the bottom.
                if (stay != null && (details == null || state.offerUrl != null)) {
                    OutlinedButton({ actions.onOpenUrl(stay.googleUrl()) }, Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stays_google))
                    }
                }
            }
        }
        BackButton(actions.onBack, Modifier.statusBarsPadding().padding(Dimens.SpaceM, Dimens.SpaceS))
        if (stay != null) {
            BottomButtons(state, actions, Modifier.align(Alignment.BottomCenter))
            if (state.watchable != null) {
                GlassStar(
                    state.watch != null,
                    actions.onWatch,
                    Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(Dimens.SpaceM, Dimens.SpaceXs),
                )
            }
        }
    }
}

/** Google Maps looks the place up by name, so nothing has to be asked from Google here. */
internal fun Stay.googleUrl(): String = Uri.parse("https://www.google.com/maps/search/").buildUpon()
    .appendQueryParameter("api", "1").appendQueryParameter("query", "$name, $place").build().toString()

@Composable
private fun StayPhotosPager(photos: List<String>) = Box {
    val pager = rememberPagerState { maxOf(photos.size, 1) }
    HorizontalPager(pager) { StayPhoto(photos.getOrNull(it), Modifier.fillMaxWidth().height(PhotoHeight)) }
    if (photos.size > 1) {
        Surface(
            Modifier.align(Alignment.BottomEnd).padding(Dimens.SpaceM),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = GLASS),
        ) {
            Text(
                stringResource(R.string.stays_photo_of, pager.currentPage + 1, photos.size),
                Modifier.padding(horizontal = CardGap, vertical = Dimens.SpaceXs),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun PlaceTitle(stay: Stay) = Column(Modifier.padding(horizontal = Dimens.SpaceXs)) {
    Text(stay.name, style = MaterialTheme.typography.headlineMedium)
    val rating = stay.rating
    Muted(
        if (rating == null) {
            stringResource(R.string.stays_place_unrated, stay.place)
        } else {
            val reviews = pluralStringResource(R.plurals.stays_reviews, stay.reviews, stay.reviews)
            stringResource(R.string.stays_place_title, stay.place, ratingText(rating), reviews)
        },
    )
}

@Composable
private fun PriceNow(stay: Stay, state: StayPlaceUiState, checking: Boolean) = SoftCard {
    val party = state.party
    val total = stay.total
    val price = stay.perNight
    Row(
        Modifier.padding(Dimens.SpaceM),
        horizontalArrangement = Arrangement.spacedBy(CardGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DateTile(party.checkIn, party.checkOut)
        Column(Modifier.weight(1f)) {
            Text(
                if (total == null) {
                    stringResource(R.string.stays_nothing_free)
                } else {
                    stringResource(R.string.stays_total, priceText(total), nightsText(party.nights))
                },
                style = MaterialTheme.typography.titleMedium,
            )
            val extras = listOfNotNull(
                peopleText(party.people),
                if (stay.breakfast) stringResource(R.string.stays_with_breakfast) else null,
                if (stay.freeCancellation) stringResource(R.string.stays_cancel_free) else null,
                stay.site?.let { stringResource(R.string.stays_on_site, it) },
            )
            Muted(extras.joinToString())
            state.details?.source?.takeIf { it.name != stay.site }?.let {
                Muted(stringResource(R.string.stays_price_source, it.name))
            }
            if (checking) Muted(stringResource(R.string.stays_checking))
        }
        if (price != null) PerNight(price)
    }
}

@Composable
private fun Offers(title: String, offers: List<StayOffer>, onOpenUrl: (String) -> Unit, source: String? = null) =
    SoftCard {
        Column(Modifier.padding(vertical = Dimens.SpaceM)) {
            Text(
                title,
                Modifier.padding(horizontal = Dimens.SpaceM),
                style = MaterialTheme.typography.titleLarge,
            )
            source?.let { Muted(it, Modifier.padding(horizontal = Dimens.SpaceM)) }
            offers.forEach { offer ->
                val url = offer.url
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = url != null) { url?.let(onOpenUrl) }
                        .padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
                    horizontalArrangement = Arrangement.spacedBy(CardGap),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(offer.site, style = MaterialTheme.typography.bodyLarge)
                        val extras = listOfNotNull(
                            if (offer.breakfast) stringResource(R.string.stays_with_breakfast) else null,
                            if (offer.freeCancellation) stringResource(R.string.stays_cancel_free) else null,
                        )
                        if (extras.isNotEmpty()) Muted(extras.joinToString())
                    }
                    Text(priceText(offer.perNight), style = MaterialTheme.typography.titleMedium)
                    if (url != null) {
                        Icon(
                            painterResource(CoreR.drawable.ic_open),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

@Composable
private fun PlaceHistory(details: StayDetails) = SoftCard {
    val stay = details.known
    val history = details.history
    val twin = details.twin
    Column(Modifier.padding(Dimens.SpaceM), verticalArrangement = Arrangement.spacedBy(Dimens.SpaceS)) {
        Text(stringResource(R.string.stays_history), style = MaterialTheme.typography.titleLarge)
        if (twin != null && stay == null) {
            val why = if (twin.error == null) R.string.stays_history_unsure else R.string.stays_history_silent
            Muted(stringResource(why, twin.source.name))
            return@Column
        }
        Muted(stringResource(R.string.stays_price_source, (twin?.source ?: details.source).name))
        if (history.isEmpty()) {
            Muted(stringResource(R.string.stays_history_none))
            return@Column
        }
        val usual = stay?.usualPerNight
        when {
            usual == null -> Muted(
                stringResource(
                    R.string.stays_history_young,
                    NEEDED_DAYS,
                    maxOf(stay?.daysSeen ?: 0, history.size),
                    NEEDED_DAYS,
                ),
            )

            else -> stay.reasonText()?.let { Good(it) } ?: Muted(stringResource(R.string.stays_usual, priceText(usual)))
        }
        PriceChart(
            history.map { it.toPoint() },
            usual,
            threshold = null,
            // The empty part shows how much is still to be collected.
            until = history.first().date.plusDays(NEEDED_DAYS.toLong()).takeIf { usual == null }?.noon(),
        )
    }
}

private fun DayPrice.toPoint() = PricePoint(date.noon(), price)

private fun LocalDate.noon() = atTime(NOON, 0).atZone(ZoneId.systemDefault()).toInstant()

@Composable
private fun Nearby(stay: Stay, details: StayDetails, onOpen: (SimilarStay) -> Unit) {
    val price = stay.perNight ?: return
    if (details.similar.isEmpty()) return
    SoftCard {
        Column(Modifier.padding(vertical = Dimens.SpaceM)) {
            Column(
                Modifier.padding(horizontal = Dimens.SpaceM),
                verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
            ) {
                Text(stringResource(R.string.stays_nearby), style = MaterialTheme.typography.titleLarge)
                val count = details.similar.size
                Muted(pluralStringResource(R.plurals.stays_nearby_count, count, count))
                stay.similarPerNight?.let { middle ->
                    val less = middle - price
                    when {
                        less >= 1 -> Good(stringResource(R.string.stays_less_than_similar, priceText(less)))
                        less <= -1 -> Muted(stringResource(R.string.stays_more_than_similar, priceText(-less)))
                    }
                }
                SimilarStrip(price, details.similar.map { it.perNight })
                StripLegend()
            }
            details.similar.sortedBy { it.perNight }.take(MAX_SIMILAR).forEach { other ->
                Row(
                    Modifier.fillMaxWidth().clickable { onOpen(other) }
                        .padding(horizontal = Dimens.SpaceM, vertical = Dimens.SpaceS),
                    horizontalArrangement = Arrangement.spacedBy(CardGap),
                ) {
                    Text(
                        other.name,
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(priceText(other.perNight), fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
private fun BottomButtons(state: StayPlaceUiState, actions: StayPlaceActions, modifier: Modifier) = Surface(
    modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.background.copy(alpha = GLASS),
) {
    Row(
        Modifier.navigationBarsPadding().padding(Dimens.SpaceM),
        horizontalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        if (state.watchable != null) {
            OutlinedButton(actions.onWatch, Modifier.weight(1f).height(ButtonHeight)) {
                Text(stringResource(if (state.watch == null) R.string.stays_watch else R.string.stays_unwatch))
            }
        }
        val url = state.offerUrl
        val stay = state.stay
        if (url == null && state.details != null && stay != null) {
            Button({ actions.onOpenUrl(stay.googleUrl()) }, Modifier.weight(1f).height(ButtonHeight)) {
                Text(stringResource(R.string.stays_find_in_google))
            }
        } else {
            Button({ url?.let(actions.onOpenUrl) }, Modifier.weight(1f).height(ButtonHeight), enabled = url != null) {
                Text(stringResource(R.string.stays_see_offer))
            }
        }
    }
}

/** The cheapest page one can open; live prices have none, but the same place elsewhere may. */
private val StayPlaceUiState.offerUrl: String?
    get() = details?.run { offers + twin?.offers.orEmpty() }?.firstNotNullOfOrNull { it.url }
