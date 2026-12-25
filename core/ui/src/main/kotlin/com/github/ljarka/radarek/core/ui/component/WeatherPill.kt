package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Sky
import com.github.ljarka.radarek.core.model.Weather
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.theme.Dimens

/** Closer than this the numbers would look more exact than they are. */
private const val ONE_NUMBER = 4

/** `zwykle 1 do 8°C`. */
@Composable
internal fun weatherText(weather: Weather): String {
    val degrees = if (weather.high - weather.low < ONE_NUMBER) {
        stringResource(R.string.weather_about, weather.high)
    } else {
        stringResource(R.string.weather_range, weather.low, weather.high)
    }
    return if (weather.sky == Sky.RAINY_SEASON) stringResource(R.string.weather_rainy_season, degrees) else degrees
}

/** Typical weather over a map: a symbol and rough temperatures. */
@Composable
internal fun WeatherPill(weather: Weather, modifier: Modifier = Modifier) =
    Surface(modifier, CircleShape, glass(), border = hairline()) {
        Row(
            Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = when (weather.sky) {
                Sky.SUN -> R.drawable.ic_sun
                Sky.CLOUDS -> R.drawable.ic_cloud
                Sky.RAIN, Sky.RAINY_SEASON -> R.drawable.ic_rain
                Sky.SNOW -> R.drawable.ic_snow
            }
            val tint = MaterialTheme.colorScheme.run { if (weather.sky == Sky.SUN) secondary else onSurfaceVariant }
            Icon(painterResource(icon), contentDescription = null, Modifier.size(Dimens.SpaceM), tint)
            Text(weatherText(weather), style = MaterialTheme.typography.labelMedium)
        }
    }
