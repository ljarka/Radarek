package com.github.ljarka.radarek

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.ljarka.radarek.core.data.AppLinks
import com.github.ljarka.radarek.core.data.SettingsRepository
import com.github.ljarka.radarek.core.ui.theme.AppTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var settings: SettingsRepository

    /** A place that a tapped notification asks for, until the navigation has gone there. */
    private val requested = MutableStateFlow<Requested?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the intent is the same one, already followed.
        if (savedInstanceState == null) requested.value = intent.requested()
        val dynamicColor = settings.settings.map { it.dynamicColor }
        setContent {
            val dynamic by dynamicColor.collectAsStateWithLifecycle(initialValue = true)
            val request by requested.collectAsStateWithLifecycle()
            AppTheme(dynamicColor = dynamic) {
                AppShell(request, onRequestDone = { requested.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        requested.value = intent.requested()
    }

    private fun Intent.requested(): Requested? {
        val offerKey = getStringExtra(AppLinks.OFFER_KEY)
        return when {
            offerKey != null -> Requested.Offer(offerKey)
            getBooleanExtra(AppLinks.OPEN_SETTINGS, false) -> Requested.Settings
            else -> null
        }
    }
}
