package com.myself.wear.core

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Lisbon dates and times, written the way the phone writes them (`2026-11-25T18:00:00+00:00`). */
object Lisbon {
    private val zone: ZoneId = ZoneId.of("Europe/Lisbon")
    private val iso: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")
    private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun today(now: Long): String = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()

    fun format(now: Long): String = Instant.ofEpochMilli(now).atZone(zone).truncatedTo(ChronoUnit.SECONDS).format(iso)

    /** "14:32" (Lisbon) for an ISO time, or null. */
    fun clock(isoTime: String): String? =
        runCatching { OffsetDateTime.parse(isoTime).atZoneSameInstant(zone).format(clock) }.getOrNull()

    /** "14:32" (Lisbon) for a wall-clock time. */
    fun clock(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(clock)

    /** "14:32:05" (Lisbon): the end of a rest, read on a dimmed screen that shows no seconds. */
    fun clockSeconds(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"))

    /** Whole minutes between two ISO times, at least 1. */
    fun minutes(start: String, end: String): Int? = runCatching {
        val from = OffsetDateTime.parse(start)
        val to = OffsetDateTime.parse(end)
        ChronoUnit.MINUTES.between(from, to).toInt().coerceAtLeast(1)
    }.getOrNull()
}
