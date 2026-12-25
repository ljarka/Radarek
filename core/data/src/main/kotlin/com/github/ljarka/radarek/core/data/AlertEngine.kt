package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.domain.AlertDecision
import com.github.ljarka.radarek.core.domain.AlertDeduplicator
import com.github.ljarka.radarek.core.domain.AlertEvaluator
import com.github.ljarka.radarek.core.domain.LastAlert
import com.github.ljarka.radarek.core.domain.SourceHealth
import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.model.Deal
import com.github.ljarka.radarek.core.model.DealReason
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.Places
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.WatchRule
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

/** Shows a logged alert to the user. Implemented with Android notifications, replaced in tests. */
interface AlertNotifier {
    fun notify(alert: AlertEntry)
}

/** Turns scan results into alerts: evaluates, drops repeats, logs, notifies. */
class AlertEngine @Inject constructor(
    private val prices: PriceRepository,
    private val alerts: AlertRepository,
    private val runs: SourceRunRepository,
    private val settings: SettingsRepository,
    private val notifier: AlertNotifier,
    private val texts: AlertTexts,
    private val clock: Clock,
) {
    /**
     * Alerts for [offers] that meet [rule]. [scanStartedAt] keeps this scan's own prices out of the
     * median. At most one alert per destination and [MAX_PER_RULE] per scan, cheapest first, so an
     * "anywhere" rule cannot flood the phone.
     */
    suspend fun onRuleChecked(rule: WatchRule, offers: List<FlightOffer>, scanStartedAt: Instant) {
        val current = settings.current()
        val evaluator = AlertEvaluator(current.minSamples)
        val deals = offers.mapNotNull { offer ->
            val history = prices.routeHistory(offer, minOf(scanStartedAt, offer.fetchedAt), rule.includeBaggageInAlert)
            val baggage = current.baggage.estimate(offer)
            // The limit is for a price with a bag, and this one is not known.
            if (baggage == null && rule.includeBaggageInAlert) return@mapNotNull null
            val decision = evaluator.evaluate(rule, offer.price, baggage ?: 0.0, history)
            (decision as? AlertDecision.Deal)?.let { offer to it }
        }
        deals.sortedBy { (_, deal) -> deal.price }
            .distinctBy { (offer, _) -> offer.destination }
            .filter { (offer, deal) -> isNews(offer.offerKey, deal.price, rule.cooldownHours) }
            .take(MAX_PER_RULE)
            .forEach { (offer, deal) -> send(texts.deal(rule, offer, deal, clock.instant())) }
    }

    /** Alerts when a monitored bookmark reaches the price the user is waiting for. */
    suspend fun onSavedChecked(saved: SavedOffer, latest: FlightOffer) {
        val target = saved.alertTargetPricePln ?: return
        if (latest.price > target || alerts.lastFor(latest.offerKey)?.muted == true) return
        // Alerts of rules do not count here: reaching the target is news of its own.
        val last = alerts.lastTargetFor(latest.offerKey)?.toLastAlert()
        val targetWasLowered = last != null && last.pricePln > target
        if (targetWasLowered ||
            AlertDeduplicator.shouldSend(last, latest.price, clock.instant(), DEFAULT_COOLDOWN_HOURS)
        ) {
            send(texts.target(latest, target, clock.instant()))
        }
    }

    /**
     * The best of the server's [deals], when it is far below what its route usually costs. "Lowest yet" and "among the
     * cheapest" are not enough: with a short history they happen all the time. One alert a day, and the same
     * destination again only after [DESTINATION_COOLDOWN], unless it gets clearly cheaper.
     */
    suspend fun onDealsFound(deals: List<Deal>) {
        val now = clock.instant()
        val sent = alerts.sentAfter(AlertType.EXCEPTIONAL, now - DESTINATION_COOLDOWN)
        if (sent.any { it.sentAt > now - ONE_DAY }) return
        val best = deals.filter { it.reason == DealReason.BELOW_USUAL && it.usualPrice != null }
            .sortedBy { it.offer.price / (it.usualPrice ?: Double.MAX_VALUE) }
            .firstOrNull { deal ->
                val offer = deal.offer
                val sameDestination = sent.firstOrNull { "_${offer.destination}_" in it.subjectKey }?.toLastAlert()
                val hours = DESTINATION_COOLDOWN.toHours().toInt()
                AlertDeduplicator.shouldSend(sameDestination?.copy(muted = false), offer.price, now, hours) &&
                    isNews(offer.offerKey, offer.price, DEFAULT_COOLDOWN_HOURS)
            } ?: return
        // The details of the trip open from the price history.
        prices.record(listOf(best.offer))
        send(texts.exceptional(best, now))
    }

    /** Warns when a source has brought nothing several times in a row, and not again until it has worked. */
    suspend fun onSourcesChecked(sourceIds: Set<String>) {
        for (id in sourceIds) {
            val recent = runs.recent(id)
            val last = alerts.lastFor(id)
            val isNew = last == null || (!last.muted && runs.workedAfter(id, last.sentAt))
            if (SourceHealth.isBroken(recent) && isNew) {
                send(texts.health(recent.first(), clock.instant()))
            }
        }
    }

    private suspend fun isNews(offerKey: String, price: Double, cooldownHours: Int): Boolean {
        val last = alerts.lastFor(offerKey)?.toLastAlert()
        return AlertDeduplicator.shouldSend(last, price, clock.instant(), cooldownHours)
    }

    private fun AlertEntry.toLastAlert() = LastAlert(pricePln ?: Double.MAX_VALUE, sentAt, muted)

    private suspend fun send(alert: AlertEntry) {
        val id = alerts.add(alert)
        notifier.notify(alert.copy(id = id))
    }

    companion object {
        const val MAX_PER_RULE = 5
        const val DEFAULT_COOLDOWN_HOURS = 48
        private val ONE_DAY: Duration = Duration.ofHours(24)
        private val DESTINATION_COOLDOWN: Duration = Duration.ofDays(7)
    }
}

/** Words of the alerts. Test data says so in every title. */
class AlertTexts @Inject constructor(private val registry: SourceRegistry) {
    fun deal(rule: WatchRule, offer: FlightOffer, deal: AlertDecision.Deal, now: Instant): AlertEntry {
        val parts = listOfNotNull(
            offer.datesText(),
            offer.cachedText(),
            deal.dropPct?.let { "${it.toInt()}% poniżej mediany (${deal.median?.toInt()} zł)" },
            "z bagażem".takeIf { rule.includeBaggageInAlert },
            "reguła: ${rule.name}",
        )
        return entry(offer, deal.price, parts, now).copy(watchRuleId = rule.id, medianPricePln = deal.median)
    }

    fun target(offer: FlightOffer, target: Double, now: Instant): AlertEntry = entry(
        offer,
        offer.price,
        listOfNotNull(offer.datesText(), offer.cachedText(), "Twój próg: ${target.toInt()} zł"),
        now,
    )

    fun exceptional(deal: Deal, now: Instant): AlertEntry {
        val offer = deal.offer
        val usual = checkNotNull(deal.usualPrice) { "Without a usual price nothing is exceptional" }
        val drop = ((1 - offer.price / usual) * 100).toInt()
        val parts = listOfNotNull(
            offer.datesText(),
            offer.cachedText(),
            "$drop% taniej niż zwykle (${usual.toInt()} zł, historia z ${deal.daysSeen} dni)",
        )
        val entry = entry(offer, offer.price, parts, now)
        return entry.copy(
            type = AlertType.EXCEPTIONAL,
            title = "Wyjątkowa okazja: ${entry.title}",
            medianPricePln = usual,
        )
    }

    fun health(run: com.github.ljarka.radarek.core.model.SourceRun, now: Instant): AlertEntry {
        val name = (registry.real.map { it.info } + registry.fake.info + SelfHostedSearchRepository.SERVER)
            .find { it.id == run.sourceId }?.name ?: Places.source(run.sourceId)
        val reason = listOfNotNull(run.status.name, run.errorMessage).joinToString(": ")
        return AlertEntry(
            subjectKey = run.sourceId,
            type = AlertType.HEALTH,
            title = "$name nie zwraca cen",
            message = "${SourceHealth.WARN_AFTER} sprawdzenia z rzędu bez wyniku. $reason",
            sentAt = now,
        )
    }

    private fun entry(offer: FlightOffer, price: Double, parts: List<String>, now: Instant) = AlertEntry(
        subjectKey = offer.offerKey,
        type = AlertType.DEAL,
        title =
            (if (offer.isTestData) "[TEST] " else "") + "${offer.origin} → ${offer.destination} za ${price.toInt()} zł",
        message = parts.joinToString(" · "),
        pricePln = price,
        bookingUrl = offer.bookingUrl,
        sentAt = now,
    )

    /** Nobody should run to buy a ticket at a price from the day before yesterday. */
    private fun FlightOffer.cachedText(): String? = when {
        !isCached -> null

        else -> foundOn?.let { "cena z ${DATE.format(it)}, sprawdź ją u linii" }
            ?: "cena sprzed kilku dni, sprawdź ją u linii"
    }

    private fun FlightOffer.datesText(): String {
        val back = returnDate ?: return DATE.format(departDate)
        if (isSeparateTickets) {
            val names = airlines.joinToString(transform = Places::airline)
            return "${DATE.format(departDate)} – ${DATE.format(back)} · ${tickets.size} osobne bilety: $names"
        }
        val wayBack = " · dwa bilety, powrót ${returnFrom ?: destination} → ${returnTo ?: origin}".takeIf { isOpenJaw }
        return "${DATE.format(departDate)} – ${DATE.format(back)}" + wayBack.orEmpty()
    }

    private companion object {
        val DATE: java.time.format.DateTimeFormatter =
            java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", java.util.Locale.forLanguageTag("pl"))
    }
}
