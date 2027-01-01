package com.github.ljarka.radarek.feature.stays

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.data.StayPhotos
import com.github.ljarka.radarek.core.ui.R as CoreR

private val BedSize = 40.dp

/** Where [StayPhoto] takes pictures from; tests give their own. */
class PhotoSource(val ready: (String) -> Bitmap?, val load: suspend (String) -> Bitmap?)

val LocalPhotoSource = staticCompositionLocalOf { PhotoSource({ null }, { null }) }

@Composable
internal fun WithPhotos(photos: StayPhotos, content: @Composable () -> Unit) {
    val source = remember(photos) { PhotoSource(photos::ready, photos::load) }
    CompositionLocalProvider(LocalPhotoSource provides source, content = content)
}

/** A photo of a place, or a bed while there is none. */
@Composable
internal fun StayPhoto(url: String?, modifier: Modifier = Modifier) {
    val source = LocalPhotoSource.current
    var picture by remember(url) { mutableStateOf(url?.let(source.ready)) }
    LaunchedEffect(url) { if (url != null && picture == null) picture = source.load(url) }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        val shown = picture
        if (shown == null) {
            Icon(
                painterResource(CoreR.drawable.ic_bed),
                contentDescription = null,
                Modifier.size(BedSize),
                tint = MaterialTheme.colorScheme.outline,
            )
        } else {
            Image(
                shown.asImageBitmap(),
                contentDescription = null,
                Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        }
    }
}
