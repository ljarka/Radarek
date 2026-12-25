package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.database.AlertLogEntity
import com.github.ljarka.radarek.core.database.PriceHistoryEntity
import com.github.ljarka.radarek.core.database.SavedOfferEntity
import com.github.ljarka.radarek.core.database.SourceRunEntity
import com.github.ljarka.radarek.core.database.WatchRuleEntity
import com.github.ljarka.radarek.core.model.AlertEntry
import com.github.ljarka.radarek.core.model.AlertType
import com.github.ljarka.radarek.core.model.FlightOffer
import com.github.ljarka.radarek.core.model.HourRange
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SavedOffer
import com.github.ljarka.radarek.core.model.SavedStatus
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.Ticket
import com.github.ljarka.radarek.core.model.WatchRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.serialization.json.Json

internal val dataJson = Json { ignoreUnknownKeys = true }

internal fun FlightOffer.toEntity(baggagePln: Double) = PriceHistoryEntity(
    source = sourceId,
    offerKey = offerKey,
    origin = origin,
    destination = destination,
    departDate = departDate.toString(),
    returnDate = returnDate?.toString(),
    departTime = departTime?.toString(),
    returnTime = returnTime?.toString(),
    tripDays = tripDays,
    airline = airline,
    stops = stops,
    isDirect = isDirect,
    pricePln = price,
    originalPrice = originalPrice,
    originalCurrency = originalCurrency,
    baggageEstimatePln = baggagePln,
    bookingUrl = bookingUrl,
    fetchedAt = fetchedAt.toEpochMilli(),
    returnFrom = returnFrom,
    returnTo = returnTo,
    returnBookingUrl = returnBookingUrl,
    foundOn = foundOn?.toString(),
    ticketsJson = tickets.takeIf { it.isNotEmpty() }?.let(dataJson::encodeToString),
)

internal fun PriceHistoryEntity.toModel() = FlightOffer(
    sourceId = source,
    airline = airline,
    origin = origin,
    destination = destination,
    departDate = LocalDate.parse(departDate),
    returnDate = returnDate?.let(LocalDate::parse),
    departTime = departTime?.let(LocalTime::parse),
    returnTime = returnTime?.let(LocalTime::parse),
    stops = stops,
    price = pricePln,
    originalPrice = originalPrice,
    originalCurrency = originalCurrency,
    bookingUrl = bookingUrl,
    fetchedAt = Instant.ofEpochMilli(fetchedAt),
    returnFrom = returnFrom,
    returnTo = returnTo,
    returnBookingUrl = returnBookingUrl,
    foundOn = foundOn?.let(LocalDate::parse),
    tickets = ticketsJson?.let { dataJson.decodeFromString<List<Ticket>>(it) }.orEmpty(),
)

internal fun SavedOffer.toEntity() = SavedOfferEntity(
    id = id,
    offerKey = offer.offerKey,
    status = status.name,
    note = note,
    savedAt = savedAt.toEpochMilli(),
    snapshotJson = dataJson.encodeToString(offer),
    alertTargetPricePln = alertTargetPricePln,
)

internal fun SavedOfferEntity.toModel() = SavedOffer(
    id = id,
    offer = dataJson.decodeFromString(snapshotJson),
    status = SavedStatus.valueOf(status),
    note = note,
    savedAt = Instant.ofEpochMilli(savedAt),
    alertTargetPricePln = alertTargetPricePln,
)

internal fun WatchRule.toEntity() = WatchRuleEntity(
    id = id,
    name = name,
    originsJson = dataJson.encodeToString(origins),
    destinationsJson = dataJson.encodeToString(destinations),
    tripDaysJson = dataJson.encodeToString(tripDays),
    departWeekdaysJson = dataJson.encodeToString(departWeekdays),
    returnWeekdaysJson = dataJson.encodeToString(returnWeekdays),
    airlinesJson = dataJson.encodeToString(airlines),
    monthsAhead = monthsAhead,
    exactDepart = exactDepart?.toString(),
    exactReturn = exactReturn?.toString(),
    directOnly = directOnly,
    maxPricePln = maxPricePln,
    includeBaggageInAlert = includeBaggageInAlert,
    minDropVsMedianPct = minDropVsMedianPct,
    cooldownHours = cooldownHours,
    enabled = enabled,
    lastCheckedAt = lastCheckedAt?.toEpochMilli(),
    lastStatus = lastStatus?.name,
    departFromHour = departHours.from,
    departToHour = departHours.to,
    returnFromHour = returnHours.from,
    returnToHour = returnHours.to,
    openJaw = openJaw,
    separateTickets = separateTickets,
)

internal fun WatchRuleEntity.toModel() = WatchRule(
    id = id,
    name = name,
    origins = dataJson.decodeFromString(originsJson),
    destinations = dataJson.decodeFromString(destinationsJson),
    tripDays = dataJson.decodeFromString(tripDaysJson),
    departWeekdays = dataJson.decodeFromString(departWeekdaysJson),
    returnWeekdays = dataJson.decodeFromString(returnWeekdaysJson),
    airlines = dataJson.decodeFromString(airlinesJson),
    monthsAhead = monthsAhead,
    exactDepart = exactDepart?.let(LocalDate::parse),
    exactReturn = exactReturn?.let(LocalDate::parse),
    directOnly = directOnly,
    maxPricePln = maxPricePln,
    includeBaggageInAlert = includeBaggageInAlert,
    minDropVsMedianPct = minDropVsMedianPct,
    cooldownHours = cooldownHours,
    enabled = enabled,
    lastCheckedAt = lastCheckedAt?.let(Instant::ofEpochMilli),
    lastStatus = lastStatus?.let(RunStatus::valueOf),
    departHours = HourRange(departFromHour, departToHour),
    returnHours = HourRange(returnFromHour, returnToHour),
    openJaw = openJaw,
    separateTickets = separateTickets,
)

internal fun AlertEntry.toEntity() = AlertLogEntity(
    id = id,
    offerKey = subjectKey,
    watchRuleId = watchRuleId,
    alertType = type.name,
    title = title,
    message = message,
    lastPricePln = pricePln,
    medianPricePln = medianPricePln,
    bookingUrl = bookingUrl,
    lastSentAt = sentAt.toEpochMilli(),
    muted = muted,
)

internal fun AlertLogEntity.toModel() = AlertEntry(
    id = id,
    subjectKey = offerKey,
    watchRuleId = watchRuleId,
    type = AlertType.valueOf(alertType),
    title = title,
    message = message,
    pricePln = lastPricePln,
    medianPricePln = medianPricePln,
    bookingUrl = bookingUrl,
    sentAt = Instant.ofEpochMilli(lastSentAt),
    muted = muted,
)

internal fun SourceRun.toEntity() = SourceRunEntity(
    sourceId = sourceId,
    status = status.name,
    offersFound = offersFound,
    httpCode = httpCode,
    errorMessage = errorMessage,
    ranAt = ranAt.toEpochMilli(),
    durationMs = durationMs,
)

internal fun SourceRunEntity.toModel() = SourceRun(
    sourceId = sourceId,
    status = RunStatus.valueOf(status),
    offersFound = offersFound,
    httpCode = httpCode,
    errorMessage = errorMessage,
    ranAt = Instant.ofEpochMilli(ranAt),
    durationMs = durationMs,
)
