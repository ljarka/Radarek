package com.github.ljarka.radarek.core.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.Sky
import com.github.ljarka.radarek.core.model.TravelWarning
import com.github.ljarka.radarek.core.model.TravelWarnings
import com.github.ljarka.radarek.core.model.TypicalWeather
import com.github.ljarka.radarek.core.ui.R
import com.github.ljarka.radarek.core.ui.format.monthName
import com.github.ljarka.radarek.core.ui.theme.Dimens
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Closer than this the numbers would look more exact than they are. */
private const val ONE_NUMBER = 4

private val PillRadius = 16.dp
private const val NAMED_COUNTRIES = 2
private val CHECKED = DateTimeFormatter.ofPattern("d.MM.yyyy", Locale.ROOT)

/** `1 do 8°C`, or `Miami 18 do 25°C` when it is only about one place or month. */
@Composable
internal fun weatherText(typical: TypicalWeather): String {
    val weather = typical.weather
    val degrees = if (weather.high - weather.low < ONE_NUMBER) {
        stringResource(R.string.weather_about, weather.high)
    } else {
        stringResource(R.string.weather_range, weather.low, weather.high)
    }
    val about = typical.airport?.let(Places::city) ?: typical.month?.let(::monthName)
    val text = if (about == null) degrees else stringResource(R.string.weather_of, about, degrees)
    return if (weather.sky == Sky.RAINY_SEASON) stringResource(R.string.weather_rainy_season, text) else text
}

/** Typical weather over a map: a symbol and rough temperatures, in two lines when places or months differ a lot. */
@Composable
internal fun WeatherPill(typical: List<TypicalWeather>, modifier: Modifier = Modifier) =
    Surface(modifier, RoundedCornerShape(PillRadius), glass(), border = hairline()) {
        PillLines { typical.forEach { WeatherLine(it) } }
    }

/** `Rosja: MSZ odradza podróże (25.12.2026)`. */
@Composable
internal fun warningText(warning: TravelWarning): String {
    val more = warning.countries.size - NAMED_COUNTRIES
    val names = warning.countries.take(NAMED_COUNTRIES).joinToString() + if (more > 0) " +$more" else ""
    val text = if (warning.flights) R.string.warning_travel else R.string.warning_no_flights
    return stringResource(text, names, CHECKED.format(TravelWarnings.checkedOn))
}

/** Warnings of the foreign ministry, in the same place and look as the weather. */
@Composable
internal fun WarningPill(warnings: List<TravelWarning>, modifier: Modifier = Modifier) =
    Surface(modifier, RoundedCornerShape(PillRadius), glass(), border = hairline()) {
        PillLines {
            val icon = rememberVectorPainter(Icons.Filled.Warning)
            warnings.forEach { PillLine(icon, MaterialTheme.colorScheme.error, warningText(it)) }
        }
    }

@Composable
private fun PillLines(lines: @Composable () -> Unit) = Column(
    Modifier.padding(start = 10.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
    verticalArrangement = Arrangement.spacedBy(Dimens.SpaceXs),
) { lines() }

@Composable
private fun WeatherLine(typical: TypicalWeather) {
    val sky = typical.weather.sky
    val icon = when (sky) {
        Sky.SUN -> R.drawable.ic_sun
        Sky.CLOUDS -> R.drawable.ic_cloud
        Sky.RAIN, Sky.RAINY_SEASON -> R.drawable.ic_rain
        Sky.SNOW -> R.drawable.ic_snow
    }
    val tint = MaterialTheme.colorScheme.run { if (sky == Sky.SUN) secondary else onSurfaceVariant }
    PillLine(painterResource(icon), tint, weatherText(typical))
}

@Composable
private fun PillLine(icon: Painter, tint: Color, text: String) = Row(
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Icon(icon, contentDescription = null, Modifier.size(Dimens.SpaceM), tint)
    Text(text, style = MaterialTheme.typography.labelMedium)
}
