package com.github.ljarka.radarek

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.AppLinks
import com.github.ljarka.radarek.core.data.Connectivity
import com.github.ljarka.radarek.core.data.SavedOfferRepository
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.data.StayLink
import com.github.ljarka.radarek.core.data.StayWatches
import com.github.ljarka.radarek.core.data.WatchRepository
import com.github.ljarka.radarek.core.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var watches: WatchRepository

    @Inject lateinit var saved: SavedOfferRepository

    @Inject lateinit var stays: StayWatches

    @Inject lateinit var connectivity: Connectivity

    /** A place that a tapped notification asks for, until the navigation has gone there. */
    private val requested = MutableStateFlow<Requested?>(null)

    /** The app speaks only Polish, so plurals must follow Polish also on a phone set to another language. */
    override fun attachBaseContext(newBase: Context) {
        val polish = Configuration().apply { setLocale(Locale.forLanguageTag("pl")) }
        super.attachBaseContext(newBase.createConfigurationContext(polish))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the intent is the same one, already followed.
        if (savedInstanceState == null) requested.value = intent.requested()
        val dynamicColor = settings.settings.map { it.dynamicColor }
        val waitsForAlerts = combine(
            watches.rules,
            saved.offers,
            settings.settings,
            stays.state,
        ) { rules, offers, current, stays ->
            rules.any { it.enabled } || offers.any { it.alertTargetPricePln != null } ||
                stays.watches.any { it.enabled } ||
                (current.exceptionalDeals && current.serverOn)
        }
        // Changing networks takes a moment, which is not worth a message.
        val steadyOnline = connectivity.online.mapLatest { online ->
            if (!online) delay(OFFLINE_AFTER_MS)
            online
        }
        setContent {
            val online by steadyOnline.collectAsStateWithLifecycle(initialValue = true)
            val waits by waitsForAlerts.collectAsStateWithLifecycle(initialValue = false)
            if (waits) AskForNotifications()
            val dynamic by dynamicColor.collectAsStateWithLifecycle(initialValue = false)
            val request by requested.collectAsStateWithLifecycle()
            AppTheme(dynamicColor = dynamic) {
                AppShell(request, online, onRequestDone = { requested.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.requested()
    }

    private fun Intent.requested(): Requested? {
        val offerKey = getStringExtra(AppLinks.OFFER_KEY)
        val stay = StayLink.from(this)
        return when {
            stay != null -> Requested.Stay(stay)
            offerKey != null -> Requested.Offer(offerKey)
            getBooleanExtra(AppLinks.OPEN_SETTINGS, false) -> Requested.Settings
            else -> null
        }
    }
}

private const val OFFLINE_AFTER_MS = 2_000L

/** Asks as soon as there is something to be notified about. Android shows nothing when it is already decided. */
@Composable
private fun AskForNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    var asked by rememberSaveable { mutableStateOf(false) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (!asked) request.launch(Manifest.permission.POST_NOTIFICATIONS)
        asked = true
    }
}
