package com.myselfmanager.app.export

import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.platform.pad2
import com.myselfmanager.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant

/** Calendar days for this app are always Europe/Lisbon, not the phone's current zone. */
object LisbonTime {
    val zone: TimeZone = TimeZone.of("Europe/Lisbon")

    /**
     * `yyyy-MM-ddTHH:mm:ss` plus an always-numeric offset. Winter dates in Lisbon are
     * UTC+0, which ISO formatters print as `Z`. The day files keep `+00:00` / `+01:00`
     * so older days match the summer ones.
     */
    fun format(instant: Instant): String {
        val local = instant.toLocalDateTime(zone)
        val offsetSeconds = zone.offsetAt(instant).totalSeconds
        val sign = if (offsetSeconds < 0) "-" else "+"
        val offsetMinutes = abs(offsetSeconds) / 60
        return buildString {
            append(local.date.toString())
            append('T')
            append(pad2(local.hour)).append(':').append(pad2(local.minute)).append(':').append(pad2(local.second))
            append(sign).append(pad2(offsetMinutes / 60)).append(':').append(pad2(offsetMinutes % 60))
        }
    }

    fun today(now: Instant = Clock.System.now()): LocalDate = now.toLocalDateTime(zone).date

    /** Inclusive start, exclusive end of the Lisbon calendar day. */
    fun dayRange(date: LocalDate): Pair<Instant, Instant> {
        val start = date.atStartOfDayIn(zone)
        val end = date.plusDays(1).atStartOfDayIn(zone)
        return start to end
    }

    fun delayUntil(hour: Int, minute: Int = 0, now: Instant = Clock.System.now()): Duration {
        val today = now.toLocalDateTime(zone).date
        val at = LocalTime(hour, minute)
        var next = LocalDateTime(today, at).toInstant(zone)
        if (next <= now) {
            next = LocalDateTime(today.plusDays(1), at).toInstant(zone)
        }
        return next - now
    }
}

fun healthFileName(date: LocalDate): String = "health_$date.json"

/**
 * Days a sync should export.
 *
 * A normal run always includes today and yesterday (late Samsung Health writes)
 * plus any earlier day still waiting to upload. A backfill also includes the
 * last [backfillDays] Lisbon calendar days, counting today.
 */
fun datesForRun(
    today: LocalDate,
    pending: Set<LocalDate>,
    backfillDays: Int? = null,
): List<LocalDate> {
    val requested = if (backfillDays != null) {
        require(backfillDays > 0) { "backfillDays must be positive" }
        (0 until backfillDays).map { today.minusDays(it) }
    } else {
        listOf(today, today.minusDays(1))
    }
    return (requested + pending).distinct().sorted()
}
