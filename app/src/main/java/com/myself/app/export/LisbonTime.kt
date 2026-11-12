package com.myself.app.export

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.util.Locale

/** Calendar days for this app are always Europe/Lisbon, not the phone's current zone. */
object LisbonTime {
    val zone: ZoneId = ZoneId.of("Europe/Lisbon")

    /**
     * Always a numeric offset. Winter dates in Lisbon are UTC+0, and
     * [DateTimeFormatter.ISO_OFFSET_DATE_TIME] prints that as `Z`. The day
     * files keep `+00:00` / `+01:00` so older days match the summer ones.
     */
    private val offsetFormat = DateTimeFormatterBuilder()
        .appendPattern("yyyy-MM-dd'T'HH:mm:ss")
        .appendOffset("+HH:MM", "+00:00")
        .toFormatter(Locale.ROOT)

    fun format(instant: Instant): String = offsetFormat.format(instant.atZone(zone))

    fun today(now: Instant = Instant.now()): LocalDate = now.atZone(zone).toLocalDate()

    /** Inclusive start, exclusive end of the Lisbon calendar day. */
    fun dayRange(date: LocalDate): Pair<Instant, Instant> {
        val start = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant()
        return start to end
    }

    fun delayUntil(hour: Int, minute: Int = 0, now: Instant = Instant.now()): Duration {
        val zoned = now.atZone(zone)
        var next = zoned.toLocalDate().atTime(hour, minute).atZone(zone)
        if (!next.toInstant().isAfter(now)) {
            next = next.plusDays(1)
        }
        return Duration.between(now, next.toInstant())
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
        (0 until backfillDays).map { today.minusDays(it.toLong()) }
    } else {
        listOf(today, today.minusDays(1))
    }
    return (requested + pending).distinct().sorted()
}
