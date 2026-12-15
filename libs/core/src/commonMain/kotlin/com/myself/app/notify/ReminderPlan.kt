package com.myself.app.notify

import com.myself.app.export.LisbonTime
import com.myself.app.platform.currentTimeMillis
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * Reminder times are wall-clock times in Lisbon ([LocalDateTime] + [zone]), like the
 * `ZonedDateTime` values they replace: comparisons and `plusMinutes` go through the
 * instant, `plusDays` keeps the clock time, and a time inside the spring-forward gap
 * moves forward by the gap.
 */

/** [local] as java.time's `atZone` resolves it (a time in the DST gap moves forward). */
fun resolveIn(local: LocalDateTime, zone: TimeZone): LocalDateTime =
    local.toInstant(zone).toLocalDateTime(zone)

/** The instant of this wall-clock time in [zone]. */
fun LocalDateTime.instantIn(zone: TimeZone): Instant = toInstant(zone)

/** `a.isAfter(b)` on the timeline. */
fun isLater(a: LocalDateTime, b: LocalDateTime, zone: TimeZone): Boolean = a.instantIn(zone) > b.instantIn(zone)

/** `now.plusMinutes(1)` on the timeline. */
fun oneMinuteAfter(now: LocalDateTime, zone: TimeZone): Instant = now.instantIn(zone) + 1.minutes

/** [hour]:[minute] on [date] in [zone] (a time in the DST gap moves forward). */
fun wallClock(date: LocalDate, hour: Int, minute: Int, zone: TimeZone): LocalDateTime =
    resolveIn(LocalDateTime(date, LocalTime(hour, minute)), zone)

/** Same clock time [days] later (java `ZonedDateTime.plusDays`). */
fun LocalDateTime.plusLocalDays(days: Int, zone: TimeZone): LocalDateTime =
    resolveIn(LocalDateTime(date.plusDays(days), time), zone)

/** Local arithmetic with no zone, like `LocalDateTime.minusMinutes`. */
fun LocalDateTime.minusLocalMinutes(minutes: Long): LocalDateTime =
    (toInstant(TimeZone.UTC) - minutes.minutes).toLocalDateTime(TimeZone.UTC)

/** Whole minutes from [a] to [b] as local times, like `Duration.between(a, b).toMinutes()`. */
fun localMinutesBetween(a: LocalDateTime, b: LocalDateTime): Long =
    (b.toInstant(TimeZone.UTC) - a.toInstant(TimeZone.UTC)).inWholeMinutes

/** `LocalTime.minusMinutes`, wrapping around midnight. */
fun LocalTime.minusMinutesWrapped(minutes: Long): LocalTime {
    val day = 24 * 60 * 60
    val seconds = ((toSecondOfDay() - minutes * 60) % day + day) % day
    return LocalTime.fromSecondOfDay(seconds.toInt())
}

fun nextWeekdayAlarm(
    now: LocalDateTime,
    day: DayOfWeek,
    hour: Int,
    minute: Int,
    zone: TimeZone = LisbonTime.zone,
): LocalDateTime {
    var date = now.date
    repeat(8) {
        val at = wallClock(date, hour, minute, zone)
        if (date.dayOfWeek == day && isLater(at, now, zone)) return at
        date = date.plusDays(1)
    }
    return now.plusLocalDays(7, zone)
}

/** [doneToday] moves the reminder to tomorrow, e.g. when today's Mind session is already done. */
fun nextDailyAlarm(
    now: LocalDateTime,
    hour: Int,
    minute: Int,
    doneToday: Boolean = false,
    zone: TimeZone = LisbonTime.zone,
): LocalDateTime {
    var at = wallClock(now.date, hour, minute, zone)
    if (doneToday || !isLater(at, now, zone)) at = at.plusLocalDays(1, zone)
    return at
}

/** Current wall-clock time in Lisbon. */
fun lisbonNow(nowMillis: Long = currentTimeMillis()): LocalDateTime =
    Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(LisbonTime.zone)

/** Epoch millis of a Lisbon wall-clock time. */
fun lisbonMillis(at: LocalDateTime): Long = at.toInstant(LisbonTime.zone).toEpochMilliseconds()

/** [at] is a Lisbon wall-clock time. */
data class TimedNote(val at: LocalDateTime, val title: String, val body: String)

