package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.Sky
import com.github.ljarka.radarek.core.model.TypicalWeather
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.monthName
import com.github.ljarka.radarek.core.ui.theme.Dimens

/** Closer than this the numbers would look more exact than they are. */
private const val ONE_NUMBER = 4

private val PillRadius = 16.dp

/** `zwykle 1 do 8°C`, or `Miami 18 do 25°C` when it is only about one place or month. */
@Composable
internal fun weatherText(typical: TypicalWeather): String {
    val weather = typical.weather
    val degrees = if (weather.high - weather.low < ONE_NUMBER) {
        stringResource(R.string.weather_about, weather.high)
    } else {
        stringResource(R.string.weather_range, weather.low, weather.high)
    }
    val about = typical.airport?.let(Places::city) ?: typical.month?.let(::monthName)
    val text = stringResource(R.string.weather_of, about ?: stringResource(R.string.weather_usually), degrees)
    return if (weather.sky == Sky.RAINY_SEASON) stringResource(R.string.weather_rainy_season, text) else text
}

/** Typical weather over a map: a symbol and rough temperatures, in two lines when places or months differ a lot. */
@Composable
internal fun WeatherPill(typical: List<TypicalWeather>, modifier: Modifier = Modifier) =
    Surface(modifier, RoundedCornerShape(PillRadius), glass(), border = hairline()) {
        Column(
            Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
        ) { typical.forEach { WeatherLine(it) } }
    }

@Composable
private fun WeatherLine(typical: TypicalWeather) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    val sky = typical.weather.sky
    val icon = when (sky) {
        Sky.SUN -> R.drawable.ic_sun
        Sky.CLOUDS -> R.drawable.ic_cloud
        Sky.RAIN, Sky.RAINY_SEASON -> R.drawable.ic_rain
        Sky.SNOW -> R.drawable.ic_snow
    }
    val tint = MaterialTheme.colorScheme.run { if (sky == Sky.SUN) secondary else onSurfaceVariant }
    Icon(painterResource(icon), contentDescription = null, Modifier.size(Dimens.SpaceM), tint)
    Text(weatherText(typical), style = MaterialTheme.typography.labelMedium)
}
