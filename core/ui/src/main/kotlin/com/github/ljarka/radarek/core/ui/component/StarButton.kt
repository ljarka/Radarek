package com.github.ljarka.radarek.core.ui.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.github.ljarka.radarek.core.ui.R

/** Adds a flight to the favourites, or removes it. Full when [starred]. */
@Composable
fun StarButton(starred: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    IconToggleButton(checked = starred, onCheckedChange = { onToggle() }, modifier = modifier) {
        Icon(
            if (starred) rememberVectorPainter(Icons.Filled.Star) else painterResource(R.drawable.ic_star_outline),
            stringResource(if (starred) R.string.star_remove else R.string.star_add),
            tint = MaterialTheme.colorScheme.secondary,
        )
    }
}
