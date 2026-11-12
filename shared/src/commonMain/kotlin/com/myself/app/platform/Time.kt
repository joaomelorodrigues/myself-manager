package com.myself.app.platform

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.minus
import kotlinx.datetime.number
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/*
 * Small bridge from the java.time calls the Android code used to kotlinx-datetime /
 * kotlin.time, which work on iOS too. Names follow java.time so ported code reads the
 * same. Prefer the kotlinx API directly in new code.
 */

fun nowInstant(): Instant = Clock.System.now()

fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

/** Monotonic millis including deep sleep (Android `SystemClock.elapsedRealtime`). */
expect fun elapsedRealtimeMillis(): Long

/** Monotonic millis, may pause in deep sleep (Android `SystemClock.uptimeMillis`). */
expect fun uptimeMillis(): Long

val systemZone: TimeZone get() = TimeZone.currentSystemDefault()

fun localDateNow(zone: TimeZone = systemZone): LocalDate = nowInstant().toLocalDateTime(zone).date

fun localTimeNow(zone: TimeZone = systemZone): LocalTime = nowInstant().toLocalDateTime(zone).time

fun localDateTimeNow(zone: TimeZone = systemZone): LocalDateTime = nowInstant().toLocalDateTime(zone)

// ---- LocalDate -------------------------------------------------------------

fun LocalDate.plusDays(days: Long): LocalDate = plus(days, DateTimeUnit.DAY)
fun LocalDate.plusDays(days: Int): LocalDate = plus(days, DateTimeUnit.DAY)
fun LocalDate.minusDays(days: Long): LocalDate = minus(days, DateTimeUnit.DAY)
fun LocalDate.minusDays(days: Int): LocalDate = minus(days, DateTimeUnit.DAY)
fun LocalDate.plusWeeks(weeks: Long): LocalDate = plus(weeks * 7, DateTimeUnit.DAY)
fun LocalDate.plusWeeks(weeks: Int): LocalDate = plus(weeks * 7, DateTimeUnit.DAY)
fun LocalDate.minusWeeks(weeks: Long): LocalDate = minus(weeks * 7, DateTimeUnit.DAY)
fun LocalDate.minusWeeks(weeks: Int): LocalDate = minus(weeks * 7, DateTimeUnit.DAY)
fun LocalDate.plusMonths(months: Long): LocalDate = plus(months, DateTimeUnit.MONTH)
fun LocalDate.plusMonths(months: Int): LocalDate = plus(months, DateTimeUnit.MONTH)
fun LocalDate.minusMonths(months: Long): LocalDate = minus(months, DateTimeUnit.MONTH)
fun LocalDate.minusMonths(months: Int): LocalDate = minus(months, DateTimeUnit.MONTH)
fun LocalDate.plusYears(years: Int): LocalDate = plus(years, DateTimeUnit.YEAR)
fun LocalDate.minusYears(years: Int): LocalDate = minus(years, DateTimeUnit.YEAR)

fun LocalDate.isBefore(other: LocalDate): Boolean = this < other
fun LocalDate.isAfter(other: LocalDate): Boolean = this > other
fun LocalDate.isEqual(other: LocalDate): Boolean = this == other

/** 1..12, like `java.time.LocalDate.getMonthValue()`. */
val LocalDate.monthValue: Int get() = month.number

fun LocalDate.lengthOfMonth(): Int = monthLength(year, month)

fun LocalDate.withDayOfMonth(day: Int): LocalDate = LocalDate(year, month, day)

/** Start of this calendar day in [zone] (java: `atStartOfDay(zone).toInstant()`). */
fun LocalDate.startOfDay(zone: TimeZone): Instant = atStartOfDayIn(zone)

fun LocalDate.toEpochDay(): Long = toEpochDays().toLong()

fun epochDayToDate(epochDay: Long): LocalDate = LocalDate.fromEpochDays(epochDay)

fun monthLength(year: Int, month: Month): Int = when (month) {
    Month.FEBRUARY -> if (isLeapYear(year)) 29 else 28
    Month.APRIL, Month.JUNE, Month.SEPTEMBER, Month.NOVEMBER -> 30
    else -> 31
}

fun isLeapYear(year: Int): Boolean = (year % 4 == 0 && year % 100 != 0) || year % 400 == 0

// ---- DayOfWeek ---------------------------------------------------------------

/** ISO day number, Monday = 1 … Sunday = 7 (java `DayOfWeek.getValue()`). */
val DayOfWeek.value: Int get() = isoDayNumber

fun dayOfWeekOf(isoDayNumber: Int): DayOfWeek = DayOfWeek(isoDayNumber)

// ---- Instant -----------------------------------------------------------------

fun Instant.plusSeconds(seconds: Long): Instant = this + seconds.seconds
fun Instant.minusSeconds(seconds: Long): Instant = this - seconds.seconds
fun Instant.plusMillis(millis: Long): Instant = this + millis.milliseconds
fun Instant.minusMillis(millis: Long): Instant = this - millis.milliseconds
fun Instant.toEpochMilli(): Long = toEpochMilliseconds()
fun Instant.isBefore(other: Instant): Boolean = this < other
fun Instant.isAfter(other: Instant): Boolean = this > other

fun instantOfEpochMilli(millis: Long): Instant = Instant.fromEpochMilliseconds(millis)

// ---- LocalTime / LocalDateTime -----------------------------------------------

/** `HH:mm`, the pattern the app uses for clock times. */
fun LocalTime.hhmm(): String = "${pad2(hour)}:${pad2(minute)}"

fun LocalDateTime.hhmm(): String = time.hhmm()

fun LocalTime.isBefore(other: LocalTime): Boolean = this < other
fun LocalTime.isAfter(other: LocalTime): Boolean = this > other
fun LocalDateTime.isBefore(other: LocalDateTime): Boolean = this < other
fun LocalDateTime.isAfter(other: LocalDateTime): Boolean = this > other

/** Minutes since midnight. */
fun LocalTime.minuteOfDay(): Int = hour * 60 + minute

fun localTimeOfMinutes(minutes: Int): LocalTime {
    val normalized = ((minutes % 1440) + 1440) % 1440
    return LocalTime(normalized / 60, normalized % 60)
}
