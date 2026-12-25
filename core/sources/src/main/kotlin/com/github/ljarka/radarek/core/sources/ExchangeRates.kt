package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.FlightOffer
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** How many PLN one unit of a foreign currency costs. */
fun interface ExchangeRates {
    /** Null when the rate is not known now. */
    suspend fun plnFor(currency: String): Double?
}

/** The offer priced in PLN, which keeps the airline's own price. Null when there is no rate for it. */
internal suspend fun ExchangeRates.toPln(offer: FlightOffer): FlightOffer? {
    if (offer.currency == FlightOffer.PLN) return offer
    val rate = plnFor(offer.currency) ?: return null
    return offer.copy(
        price = Math.round(offer.price * rate * 100) / 100.0,
        currency = FlightOffer.PLN,
        originalPrice = offer.price,
        originalCurrency = offer.currency,
    )
}

/** Average rates that the National Bank of Poland publishes on working days (table A), kept for half a day. */
class NbpExchangeRates(
    private val http: PoliteHttpClient,
    private val clock: Clock,
    private val url: HttpUrl = "https://api.nbp.pl/api/exchangerates/tables/A/?format=json".toHttpUrl(),
) : ExchangeRates {
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile
    private var known: Pair<Instant, Map<String, Double>>? = null

    @Volatile
    private var failedAt: Instant? = null

    override suspend fun plnFor(currency: String): Double? {
        val last = known
        if (last != null && last.first > clock.instant() - KEEP) return last.second[currency]
        val failed = failedAt
        // One search asks for every flight, and must not wait for a silent bank each time.
        if (failed != null && failed > clock.instant() - RETRY_AFTER) return last?.second?.get(currency)
        val fresh = download()
        failedAt = if (fresh == null) clock.instant() else null
        if (fresh != null) known = clock.instant() to fresh
        // Yesterday's rate is better than no price.
        return (fresh ?: last?.second)?.get(currency)
    }

    private suspend fun download(): Map<String, Double>? {
        val body = http.get(url).body ?: return null
        return try {
            json.decodeFromString<List<Table>>(body).firstOrNull()?.rates?.associate { it.code to it.mid }
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    @Serializable
    private data class Table(val rates: List<Rate>)

    @Serializable
    private data class Rate(val code: String, val mid: Double)

    private companion object {
        val KEEP: Duration = Duration.ofHours(12)
        val RETRY_AFTER: Duration = Duration.ofMinutes(5)
    }
}
