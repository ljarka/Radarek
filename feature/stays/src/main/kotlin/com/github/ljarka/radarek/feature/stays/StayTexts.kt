package com.github.ljarka.radarek.feature.stays

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.github.ljarka.radarek.core.domain.belowSimilarPct
import com.github.ljarka.radarek.core.domain.belowUsualPct
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.ui.format.shortDayText
import com.github.ljarka.radarek.core.ui.map.StayAreas
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt

private val polish = Locale.forLanguageTag("pl")
private const val WORTH_SAYING_PCT = 5

/** `5–7 mar` or `30 sty – 1 lut`. */
internal fun rangeText(from: LocalDate, to: LocalDate): String = if (from.month == to.month) {
    "${from.dayOfMonth}–${shortDayText(to)}"
} else {
    "${shortDayText(from)} – ${shortDayText(to)}"
}

internal fun rangeText(party: StayParty) = rangeText(party.checkIn, party.checkOut)

/** `4,5`. Ratings go from 0 to 5. */
internal fun ratingText(rating: Double): String = "%.1f".format(polish, rating)

@Composable
internal fun nightsText(nights: Int) = pluralStringResource(R.plurals.stays_nights, nights, nights)

@Composable
internal fun peopleText(people: Int) = pluralStringResource(R.plurals.stays_people, people, people)

@Composable
internal fun partyText(party: StayParty): String {
    if (party.children.isEmpty()) return pluralStringResource(R.plurals.stays_adult_count, party.adults, party.adults)
    val children = party.children.size
    return "${party.adults} + " + pluralStringResource(R.plurals.stays_child_count, children, children)
}

/** `Zakopane, ocena 4,5 (412)`, without the number of reviews when [short]. */
@Composable
internal fun Stay.placeText(short: Boolean = false): String {
    val rating = rating ?: return stringResource(R.string.stays_place_unrated, place)
    if (short) return stringResource(R.string.stays_place_short, place, ratingText(rating))
    return stringResource(R.string.stays_place_rated, place, ratingText(rating), reviews)
}

/** Why the price is good; null when there is nothing good to say. */
@Composable
internal fun Stay.reasonText(): String? {
    val usual = belowUsualPct()?.roundToInt()
    val similar = belowSimilarPct()?.roundToInt()
    return when {
        usual != null && usual >= WORTH_SAYING_PCT -> stringResource(R.string.stays_below_usual, usual)
        similar != null && similar >= WORTH_SAYING_PCT -> stringResource(R.string.stays_below_similar, similar)
        else -> null
    }
}

internal fun areasText(ids: List<String>, areas: StayAreas): String {
    val names = ids.map(areas::name)
    return if (names.size <= 2) names.joinToString() else "${names.first()} +${names.size - 1}"
}

internal val StayAmenity.label: Int
    get() = when (this) {
        StayAmenity.PARKING -> R.string.stays_parking
        StayAmenity.POOL -> R.string.stays_pool
        StayAmenity.SPA -> R.string.stays_spa
        StayAmenity.PETS -> R.string.stays_pets
        StayAmenity.KITCHEN -> R.string.stays_kitchen
        StayAmenity.WIFI -> R.string.stays_wifi
        StayAmenity.FAMILY -> R.string.stays_family
    }
