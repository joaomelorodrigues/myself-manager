package com.myself.app.backfill

import kotlinx.serialization.Serializable
import com.myself.app.export.HealthDayDocument
import com.myself.app.export.hasRecords
import com.myself.app.export.healthFileName
import com.myself.app.platform.isAfter
import com.myself.app.platform.isBefore
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Oldest instant the history probe asks Health Connect about. */
val HISTORY_FLOOR: LocalDate = LocalDate(2015, 1, 1)

const val BACKFILL_SUMMARY_NAME = "backfill_summary.json"

const val BACKFILL_ERROR_LIMIT = 40

enum class DayOutcome {
    UPLOADED,
    EMPTY,
    ERROR,
}

@Serializable
data class BackfillCursor(
    val earliest: String,
    val lastInclusive: String,
    val nextDate: String,
    val totalDays: Int,
    val doneDays: Int = 0,
    val uploaded: Int = 0,
    val emptyDays: Int = 0,
    val errorCount: Int = 0,
    val errors: List<String> = emptyList(),
    val earliestByType: Map<String, String> = emptyMap(),
    val currentDate: String? = null,
    val startedAt: String,
    val updatedAt: String,
    val finished: Boolean = false,
    val summaryUploaded: Boolean = false,
    /** Days left alone because their file was already on the NAS. */
    val alreadyOnNas: Int = 0,
)

@Serializable
data class BackfillSummaryDocument(
    val generatedAt: String,
    val earliestDate: String?,
    val throughDate: String,
    val earliestByType: Map<String, String>,
    val daysInRange: Int,
    val daysUploaded: Int,
    val daysEmpty: Int,
    val daysWithErrors: Int,
    val errors: List<String>,
    /** Days not read or sent again because `health_<date>.json` was already on the NAS. */
    val daysAlreadyOnNas: Int = 0,
)

data class EarliestScan(
    val dates: Map<String, LocalDate> = emptyMap(),
    val absent: Set<String> = emptySet(),
    val errors: List<String> = emptyList(),
)

data class BackfillProgress(
    val currentDate: String?,
    val doneDays: Int,
    val totalDays: Int,
    val uploaded: Int,
    val emptyDays: Int,
    val phase: String,
    val alreadyOnNas: Int = 0,
)

data class DayUpload(
    val success: Boolean,
    val transient: Boolean = false,
    val error: String? = null,
)

data class BackfillRunResult(
    val success: Boolean,
    val retry: Boolean,
    val message: String,
    val cursor: BackfillCursor,
)

/** Inclusive Lisbon days from [start] through [end]. */
fun inclusiveDayCount(start: LocalDate, endInclusive: LocalDate): Int {
    val between = start.daysUntil(endInclusive).toLong()
    if (between < 0) return 0
    return between.toInt() + 1
}

fun datesThrough(start: LocalDate, endInclusive: LocalDate): List<LocalDate> {
    if (endInclusive.isBefore(start)) return emptyList()
    return (0 until inclusiveDayCount(start, endInclusive)).map { start.plusDays(it) }
}

/**
 * Types worth reading on [date]. A type whose first record is later is skipped.
 * Types the probe could not classify are still read. Types with no records at
 * all ([EarliestScan.absent]) are skipped.
 */
fun typesForDay(scan: EarliestScan, date: LocalDate, allTypes: Set<String>): Set<String> {
    val started = scan.dates.filterValues { !it.isAfter(date) }.keys
    val unknown = allTypes - scan.dates.keys - scan.absent
    return started + unknown
}

/**
 * True when a backfill can leave [date] alone because `health_<date>.json` is already
 * in the NAS folder ([listed], from one listing at the start of the run).
 *
 * Today and yesterday (Lisbon) are always sent again: they can still change. So is a
 * day still pending on this phone ([pending]): its newer copy has not reached the NAS.
 */
fun alreadyOnNas(
    date: LocalDate,
    listed: Set<String>,
    today: LocalDate,
    pending: Set<LocalDate> = emptySet(),
): Boolean = date.isBefore(today.minusDays(1)) && date !in pending && healthFileName(date) in listed

/** A backfill's days, split into the ones to read and send and the ones already on the NAS. */
data class NasSplit(
    val toRead: List<LocalDate>,
    val onNas: List<LocalDate>,
)

/**
 * Splits [dates] with [alreadyOnNas]. A null [listed] means the NAS could not be
 * listed: every day is read and sent, as before the NAS was checked.
 */
fun splitByNas(
    dates: List<LocalDate>,
    listed: Set<String>?,
    today: LocalDate,
    pending: Set<LocalDate> = emptySet(),
): NasSplit {
    if (listed == null) return NasSplit(dates, emptyList())
    val (onNas, toRead) = dates.partition { alreadyOnNas(it, listed, today, pending) }
    return NasSplit(toRead, onNas)
}

/** Log line for days a backfill did not send again. */
fun alreadyOnNasNote(days: Int): String =
    if (days == 1) "1 day was already on the NAS." else "$days days were already on the NAS."

/** A day with no records is not uploaded. Read errors are a separate outcome. */
fun emptyDayOutcome(document: HealthDayDocument): DayOutcome? {
    if (document.records.hasRecords()) return null
    return if (document.readErrors.isEmpty()) DayOutcome.EMPTY else DayOutcome.ERROR
}

fun freshCursor(
    earliest: LocalDate,
    yesterday: LocalDate,
    earliestByType: Map<String, String>,
    at: String,
    probeErrors: List<String> = emptyList(),
): BackfillCursor = BackfillCursor(
    earliest = earliest.toString(),
    lastInclusive = yesterday.toString(),
    nextDate = earliest.toString(),
    totalDays = inclusiveDayCount(earliest, yesterday),
    errors = probeErrors.takeLast(BACKFILL_ERROR_LIMIT),
    errorCount = probeErrors.size,
    earliestByType = earliestByType,
    startedAt = at,
    updatedAt = at,
)

/**
 * Continue an unfinished run that started at the same earliest day.
 * A later [yesterday] extends the window. A finished run, or a newly found
 * earlier record, starts again from [earliest].
 */
fun planCursor(
    existing: BackfillCursor?,
    earliest: LocalDate,
    yesterday: LocalDate,
    earliestByType: Map<String, String>,
    at: String,
    probeErrors: List<String> = emptyList(),
): BackfillCursor {
    if (existing != null && !existing.finished && existing.earliest == earliest.toString()) {
        val end = maxOf(yesterday, LocalDate.parse(existing.lastInclusive))
        val next = LocalDate.parse(existing.nextDate)
        val daysDone = !next.isAfter(end)
        if (daysDone || !existing.summaryUploaded) {
            return existing.copy(
                lastInclusive = end.toString(),
                totalDays = inclusiveDayCount(LocalDate.parse(existing.earliest), end),
                earliestByType = earliestByType.ifEmpty { existing.earliestByType },
                updatedAt = at,
            )
        }
    }
    return freshCursor(earliest, yesterday, earliestByType, at, probeErrors)
}

fun advanceCursor(
    cursor: BackfillCursor,
    outcome: DayOutcome,
    at: String,
    error: String? = null,
): BackfillCursor {
    val next = LocalDate.parse(cursor.nextDate).plusDays(1)
    val errors = if (error.isNullOrBlank()) cursor.errors else (cursor.errors + error).takeLast(BACKFILL_ERROR_LIMIT)
    return cursor.copy(
        nextDate = next.toString(),
        doneDays = cursor.doneDays + 1,
        uploaded = cursor.uploaded + if (outcome == DayOutcome.UPLOADED) 1 else 0,
        emptyDays = cursor.emptyDays + if (outcome == DayOutcome.EMPTY) 1 else 0,
        errorCount = cursor.errorCount + if (outcome == DayOutcome.ERROR) 1 else 0,
        errors = errors,
        currentDate = null,
        updatedAt = at,
    )
}

/** Moves the cursor past [days] days whose file is already on the NAS. Not errors, not uploads. */
fun skipOnNas(cursor: BackfillCursor, days: Int, at: String): BackfillCursor {
    if (days <= 0) return cursor
    return cursor.copy(
        nextDate = LocalDate.parse(cursor.nextDate).plusDays(days).toString(),
        doneDays = cursor.doneDays + days,
        alreadyOnNas = cursor.alreadyOnNas + days,
        currentDate = null,
        updatedAt = at,
    )
}

fun summaryFrom(cursor: BackfillCursor, generatedAt: String): BackfillSummaryDocument =
    BackfillSummaryDocument(
        generatedAt = generatedAt,
        earliestDate = cursor.earliest.takeIf { it.isNotBlank() },
        throughDate = cursor.lastInclusive,
        earliestByType = cursor.earliestByType,
        daysInRange = cursor.totalDays,
        daysUploaded = cursor.uploaded,
        daysEmpty = cursor.emptyDays,
        daysWithErrors = cursor.errorCount,
        errors = cursor.errors,
        daysAlreadyOnNas = cursor.alreadyOnNas,
    )

fun summaryMessage(cursor: BackfillCursor): String {
    if (cursor.earliest.isBlank()) {
        return cursor.errors.lastOrNull()
            ?: "No Health Connect records on or after $HISTORY_FLOOR."
    }
    return buildString {
    append("Earliest record ")
    append(cursor.earliest)
    append(", through ")
    append(cursor.lastInclusive)
    append(". Uploaded ")
    append(cursor.uploaded)
    if (cursor.alreadyOnNas > 0) {
        append(", ")
        append(cursor.alreadyOnNas)
        append(" already on the NAS")
    }
    append(", skipped ")
    append(cursor.emptyDays)
    append(" empty days, ")
    append(cursor.errorCount)
    append(" errors.")
    }
}
