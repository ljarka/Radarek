package com.github.ljarka.radarek.core.data

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.AlertType
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Clock
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Where a notification leads inside the app; read by the activity that `:app` launches. */
object AppLinks {
    const val OFFER_KEY = "com.github.ljarka.radarek.OFFER_KEY"
    const val OPEN_SETTINGS = "com.github.ljarka.radarek.OPEN_SETTINGS"
}

@Singleton
class AlertNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
) : AlertNotifier {
    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val deals =
            NotificationChannel(DEALS, context.getString(R.string.channel_deals), NotificationManager.IMPORTANCE_HIGH)
        deals.description = context.getString(R.string.channel_deals_description)
        val health =
            NotificationChannel(HEALTH, context.getString(R.string.channel_health), NotificationManager.IMPORTANCE_LOW)
        health.description = context.getString(R.string.channel_health_description)
        manager.createNotificationChannels(listOf(deals, health))
    }

    fun allowed(): Boolean {
        val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        return granted && manager.areNotificationsEnabled()
    }

    override fun notify(alert: AlertEntry) {
        val builder = NotificationCompat.Builder(context, if (alert.type == AlertType.HEALTH) HEALTH else DEALS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(alert.title)
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setAutoCancel(true)
            // Nobody asked for this one, so at night it waits quietly.
            .setSilent(alert.type == AlertType.EXCEPTIONAL && LocalTime.now(clock).hour !in DAYTIME)
        if (alert.type == AlertType.HEALTH) builder.setContentIntent(openSettings()) else addDealActions(builder, alert)
        show(alert.subjectKey, builder)
    }

    /** From the settings: proves that notifications reach the user. Not logged as an alert. */
    fun sendTest() {
        val builder = NotificationCompat.Builder(context, DEALS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.test_title))
            .setContentText(context.getString(R.string.test_message))
            .setWhen(clock.millis())
            .setContentIntent(openSettings())
            .setAutoCancel(true)
        show("test", builder)
    }

    fun cancel(subjectKey: String) = manager.cancel(subjectKey, ID)

    private fun addDealActions(builder: NotificationCompat.Builder, alert: AlertEntry) {
        val details = openApp { putExtra(AppLinks.OFFER_KEY, alert.subjectKey) }
        val detailsIntent = PendingIntent.getActivity(context, code(alert, "details"), details, FLAGS)
        builder.setContentIntent(detailsIntent)
        builder.addAction(0, context.getString(R.string.action_details), detailsIntent)
        alert.bookingUrl?.let { url ->
            val airline = Intent(Intent.ACTION_VIEW, url.toUri())
            builder.addAction(
                0,
                context.getString(R.string.action_airline),
                PendingIntent.getActivity(context, code(alert, "airline"), airline, FLAGS),
            )
        }
        val mute = Intent(context, MuteReceiver::class.java).putExtra(MuteReceiver.SUBJECT_KEY, alert.subjectKey)
        builder.addAction(
            0,
            context.getString(R.string.action_mute),
            PendingIntent.getBroadcast(context, code(alert, "mute"), mute, FLAGS),
        )
    }

    private fun openSettings(): PendingIntent =
        PendingIntent.getActivity(context, 0, openApp { putExtra(AppLinks.OPEN_SETTINGS, true) }, FLAGS)

    private fun openApp(extras: Intent.() -> Unit): Intent =
        checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName)) { "No launcher activity" }
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply(extras)

    /** A different request code per offer and action, because intents that differ only in extras are the same to Android. */
    private fun code(alert: AlertEntry, action: String) = (alert.subjectKey + action).hashCode()

    @SuppressLint("MissingPermission") // allowed() has just checked it.
    private fun show(tag: String, builder: NotificationCompat.Builder) {
        if (allowed()) manager.notify(tag, ID, builder.build())
    }

    companion object {
        const val DEALS = "deals"
        const val HEALTH = "health"
        private val DAYTIME = 8..21
        private const val ID = 1
        private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    }
}

/** "Wycisz ofertę" on a notification. */
@AndroidEntryPoint
class MuteReceiver : BroadcastReceiver() {
    @Inject lateinit var alerts: AlertRepository

    @Inject lateinit var notifications: AlertNotifications

    @Inject @AppScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        val subjectKey = intent.getStringExtra(SUBJECT_KEY) ?: return
        notifications.cancel(subjectKey)
        val pending = goAsync()
        scope.launch {
            try {
                alerts.setMuted(subjectKey, true)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val SUBJECT_KEY = "subject_key"
    }
}
