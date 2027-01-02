package com.github.ljarka.radarek.feature.stays

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.github.ljarka.radarek.core.model.DayPrice
import com.github.ljarka.radarek.core.model.SimilarStay
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.model.StayDeals
import com.github.ljarka.radarek.core.model.StayDetails
import com.github.ljarka.radarek.core.model.StayKind
import com.github.ljarka.radarek.core.model.StayOffer
import com.github.ljarka.radarek.core.model.StayReason
import com.github.ljarka.radarek.core.model.StaySourceState
import com.github.ljarka.radarek.core.model.StayTwin
import com.github.ljarka.radarek.core.model.StayWeekend
import java.time.Instant
import java.time.LocalDate

/** Invented places and prices. */
internal object Samples {
    val today: LocalDate = LocalDate.parse("2027-01-01")
    val now: Instant = Instant.parse("2027-01-01T13:10:00Z")
    val source = StaySourceState("history", "Noclegownik")
    val live = StaySourceState("search", "Nocny", history = false)

    private fun stay(id: String, name: String, place: String, lat: Double, lon: Double, price: Double) = Stay(
        id, name, StayKind.GUESTHOUSE, place, lat, lon, "tatry", 4.5, 96, "photo:$id",
        LocalDate.parse("2027-01-08"), 2, price * 2, price, "Booking",
        freeCancellation = true, amenities = listOf(StayAmenity.PARKING),
    )

    val stays = listOf(
        stay("a", "Willa Siódma Turnia", "Kościelisko", 49.285, 19.89, 168.0).copy(
            rating = 5.0,
            reviews = 412,
            similarPerNight = 209.0,
            similarCount = 6,
            reason = StayReason.BELOW_SIMILAR,
        ),
        stay("b", "Dom na Zielonej Hali", "Bukowina Tatrzańska", 49.345, 20.11, 229.0)
            .copy(similarPerNight = 262.0, similarCount = 8),
        stay("c", "Pokoje pod Lasem", "Nowy Targ", 49.478, 20.03, 189.0).copy(rating = null, reviews = 0),
        stay("d", "Apartament Widokowy z Balkonem i Kominkiem", "Zakopane", 49.30, 19.96, 240.0)
            .copy(reviews = 1204),
    )

    private fun cheapest(area: String, price: Double?) = List(8) { week ->
        val friday = LocalDate.parse("2027-01-08").plusWeeks(week.toLong())
        val now = price?.plus(listOf(45, 60, 95, 110, 102, 88, 0, 22)[week])
        StayWeekend(
            area,
            friday,
            now?.let {
                stays[week % stays.size].copy(
                    id = "$area$week",
                    area = area,
                    checkIn = friday,
                    perNight = it,
                    total = it * 2,
                    reviews = 96,
                    rating = 4.5,
                )
            },
        )
    }

    val deals = StayDeals(
        source,
        now,
        regions = 12,
        daysCollected = 4,
        deals = listOf(
            stays[0].copy(checkIn = LocalDate.parse("2027-02-19")),
            stays[1].copy(area = "podlasie", place = "Białowieża", checkIn = LocalDate.parse("2027-01-29")),
        ),
        weekends = cheapest("tatry", 168.0) + cheapest("mazury", 139.0) + cheapest("bieszczady", 159.0) +
            cheapest("karkonosze", 187.0) + cheapest("podlasie", 162.0) + cheapest("kaszuby", 154.0) +
            cheapest("klodzko", 172.0) + cheapest("beskidy", 150.0) + cheapest("krakow", 125.0) +
            cheapest("roztocze", 126.0) + cheapest("wybrzeze-g", 131.0) + cheapest("wybrzeze-z", 161.0),
    )

    private fun history(days: Int) = List(days) {
        DayPrice(
            today.minusDays((days - 1L) - it),
            if (it <
                days - 6
            ) {
                255.0 + it / 5 * 4
            } else {
                262.0 - (it - days + 7) * 15
            },
        )
    }

    val details = StayDetails(
        stay = stays[0].copy(usualPerNight = 262.0, daysSeen = 30, reason = StayReason.BELOW_USUAL),
        offers = listOf(
            StayOffer("Booking", 336.0, 168.0, freeCancellation = true, url = "https://example.com/1"),
            StayOffer("Agoda", 352.0, 176.0, breakfast = true, url = "https://example.com/2"),
            StayOffer("Expedia", 380.0, 190.0),
        ),
        photos = List(12) { "photo:a$it" },
        similar = listOf(189.0, 199.0, 209.0, 215.0, 229.0, 240.0).mapIndexed { index, price ->
            SimilarStay("s$index", stays[1 + index % 3].name, price)
        },
        checkedAt = now,
        history = history(30),
        source = source,
    )

    /** Found with live prices; its history comes from the same place in the other source. */
    val withTwin = details.copy(
        stay = stays[0].copy(id = "live-1", rating = 4.65, perNight = 172.0, total = 344.0, site = live.name),
        offers = listOf(StayOffer(live.name, 344.0, 172.0, freeCancellation = true)),
        source = live,
        twin = StayTwin(source, details.stay, details.offers),
    )

    val withoutTwin = withTwin.copy(twin = StayTwin(source), history = emptyList())

    val young = details.copy(stay = stays[0].copy(daysSeen = 4), history = history(30).takeLast(4))

    /** Hills under a sky, so that the snapshots show where photos are. */
    val photos = PhotoSource(
        ready = {
            Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).also { picture ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                with(Canvas(picture)) {
                    drawColor(Color.rgb(150, 185, 205))
                    paint.color = Color.rgb(96, 128, 110)
                    drawCircle(12f, 24f, 14f, paint)
                    paint.color = Color.rgb(70, 100, 84)
                    drawCircle(32f, 26f, 15f, paint)
                }
            }
        },
        load = { null },
    )
}
