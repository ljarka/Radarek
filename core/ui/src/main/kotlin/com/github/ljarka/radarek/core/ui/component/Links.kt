package com.github.ljarka.radarek.core.ui.component

import android.content.ActivityNotFoundException
import android.content.Context
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import androidx.core.net.toUri
import com.github.ljarka.radarek.core.ui.R

/** Opens an airline's page in a browser tab over the app; Android uses the plain browser when tabs are not supported. */
fun Context.openAirlinePage(url: String) {
    try {
        CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, url.toUri())
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, R.string.no_browser, Toast.LENGTH_LONG).show()
    }
}
