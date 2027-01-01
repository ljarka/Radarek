package com.github.ljarka.radarek.core.data

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.github.ljarka.radarek.core.model.Stay
import com.github.ljarka.radarek.core.model.StayAlert
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayReason
import com.github.ljarka.radarek.core.model.StayWatch
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/** The place that a tapped notification opens. */
data class StayLink(val id: String, val party: StayParty) {
    fun into(intent: Intent): Intent = intent.putExtra(ID, id)
        .putExtra(CHECK_IN, party.checkIn.toString())
        .putExtra(NIGHTS, party.nights)
        .putExtra(ADULTS, party.adults)
        .putExtra(CHILDREN, party.children.toIntArray())

    companion object {
        private const val ID = "com.github.ljarka.radarek.STAY_ID"
        private const val CHECK_IN = "com.github.ljarka.radarek.STAY_CHECK_IN"
        private const val NIGHTS = "com.github.ljarka.radarek.STAY_NIGHTS"
        private const val ADULTS = "com.github.ljarka.radarek.STAY_ADULTS"
        private const val CHILDREN = "com.github.ljarka.radarek.STAY_CHILDREN"

        fun from(intent: Intent): StayLink? {
            val id = intent.getStringExtra(ID) ?: return null
            val checkIn = intent.getStringExtra(CHECK_IN)?.let(LocalDate::parse) ?: return null
            return StayLink(
                id,
                StayParty(
                    checkIn,
                    intent.getIntExtra(NIGHTS, 2),
                    intent.getIntExtra(ADULTS, 2),
                    intent.getIntArrayExtra(CHILDREN)?.toList().orEmpty(),
                ),
            )
        }
    }
}

@Singleton
class StayNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permission: AlertNotifications,
) : StayNotifier {
    override fun words(watch: StayWatch, stay: Stay): Pair<String, String> {
        val price = checkNotNull(stay.perNight).roundToInt()
        val dates = "${stay.checkIn.format(day)} – ${stay.checkOut.format(day)}"
        val usual = stay.usualPerNight?.roundToInt()
        val why = when (stay.reason) {
            StayReason.BELOW_USUAL, StayReason.LOWEST_YET -> context.getString(R.string.stay_alert_usual, usual)
            StayReason.BELOW_SIMILAR, null -> null
        }
        return context.getString(R.string.stay_alert_title, watch.name, price) to
            listOfNotNull(stay.name.takeIf { it != watch.name }, stay.place, dates, why).joinToString(", ")
    }

    @SuppressLint("MissingPermission") // allowed() has just checked it.
    override fun notify(alert: StayAlert) {
        if (!permission.allowed()) return
        val stay = alert.stay
        val link = StayLink(stay.id, StayParty(stay.checkIn, stay.nights, alert.adults, alert.children))
        val open = checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val notification = NotificationCompat.Builder(context, AlertNotifications.DEALS)
            .setSmallIcon(R.drawable.ic_notification_stay)
            .setContentTitle(alert.title)
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setContentIntent(PendingIntent.getActivity(context, alert.watchId.hashCode(), link.into(open), flags))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify("stay-${alert.watchId}", 1, notification)
    }

    private companion object {
        val day: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("pl"))
    }
}
