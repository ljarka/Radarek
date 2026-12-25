package com.github.ljarka.radarek.core.ui.component

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import com.github.ljarka.radarek.core.ui.R

/** Which end of the trip is being chosen: its name, symbol and color are the same on every screen. */
enum class RouteEnd(@param:StringRes val title: Int, @param:DrawableRes val icon: Int) {
    FROM(R.string.route_from, R.drawable.ic_takeoff),
    TO(R.string.route_to, R.drawable.ic_landing),
    ;

    @Composable
    @ReadOnlyComposable
    fun color(): Color = MaterialTheme.colorScheme.let { if (this == FROM) it.primary else it.secondary }
}
