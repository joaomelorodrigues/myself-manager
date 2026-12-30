package com.myselfmanager.app.backfill

import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.encode
import com.myselfmanager.app.health.HealthPermissionException
import com.myselfmanager.app.health.HealthQuota
import com.myselfmanager.app.platform.isAfter
import com.myselfmanager.app.platform.plusDays
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate

interface BackfillCursorStore {
    fun load(): BackfillCursor?
    fun save(cursor: BackfillCursor)
}

/**
 * Walks Lisbon days from the earliest record through yesterday.
 *
 * The cursor is saved before each day is finished, so a killed process
 * continues at [BackfillCursor.nextDate]. Empty days are counted and not
 * uploaded. A failed upload keeps that day's file and, when the failure is
 * transient, leaves the cursor on the same day.
 *
 * [sentDays] are the days the server has already, as the ledger had them at the start
 * of the run. Such a day is neither read nor sent again (see [alreadySent]): it is
 * counted in [BackfillCursor.alreadySent]. Yesterday and the days in [pendingDays]
 * are always sent.
 */
class HistoryBackfill(
    private val cursors: BackfillCursorStore,
    private val readDay: suspend (LocalDate, Set<String>) -> HealthDayDocument,
    private val upload: suspend (LocalDate, body: String) -> DayUpload,
    private val onUploaded: (LocalDate) -> Unit = {},
    private val onDiscard: (LocalDate) -> Unit = {},
    private val onProgress: suspend (BackfillProgress) -> Unit = {},
    private val allTypes: Set<String>,
    private val sentDays: Set<LocalDate> = emptySet(),
    private val pendingDays: Set<LocalDate> = emptySet(),
) {
    suspend fun run(
        scan: EarliestScan,
        yesterday: LocalDate,
        at: String,
    ): BackfillRunResult {
        val earliest = scan.dates.values.minOrNull()
        if (earliest == null || earliest.isAfter(yesterday)) {
            val cursor = BackfillCursor(
                earliest = earliest?.toString().orEmpty(),
                lastInclusive = yesterday.toString(),
                nextDate = yesterday.plusDays(1).toString(),
                totalDays = 0,
                errors = scan.errors.takeLast(BACKFILL_ERROR_LIMIT),
                errorCount = scan.errors.size,
                earliestByType = scan.dates.mapValues { it.value.toString() },
                startedAt = at,
                updatedAt = at,
            )
            return finish(cursor, at, emptyNote = if (earliest == null) "No Health Connect records on or after $HISTORY_FLOOR." else null)
        }
        var cursor = planCursor(
            existing = cursors.load(),
            earliest = earliest,
            yesterday = yesterday,
            earliestByType = scan.dates.mapValues { it.value.toString() },
            at = at,
            probeErrors = scan.errors,
        )
        cursors.save(cursor)
        val end = LocalDate.parse(cursor.lastInclusive)
        val today = yesterday.plusDays(1)
        fun sent(date: LocalDate): Boolean = alreadySent(date, sentDays, today, pendingDays)
        while (!LocalDate.parse(cursor.nextDate).isAfter(end)) {
            val date = LocalDate.parse(cursor.nextDate)
            if (sent(date)) {
                // A run of days the server has already: one cursor save.
                var days = 1
                while (!date.plusDays(days).isAfter(end) && sent(date.plusDays(days))) days += 1
                cursor = skipSent(cursor, days, at)
                cursors.save(cursor)
                progress(cursor, "reading")
                continue
            }
            cursor = cursor.copy(currentDate = date.toString(), updatedAt = at)
            cursors.save(cursor)
            progress(cursor, "reading")
            val document = try {
                readDay(date, typesForDay(scan, date, allTypes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: HealthPermissionException) {
                cursors.save(cursor)
                return BackfillRunResult(
                    success = false,
                    retry = false,
                    message = e.message ?: "Health Connect permission denied.",
                    cursor = cursor,
                )
            } catch (e: Exception) {
                if (HealthQuota.isRateLimit(e)) {
                    cursors.save(cursor)
                    return BackfillRunResult(
                        success = false,
                        retry = true,
                        message = "$date: Health Connect rate limit. The backfill continues from this day.",
                        cursor = cursor,
                    )
                }
                val message = "$date: ${e.message ?: (e::class.simpleName ?: "Error")}"
                cursor = advanceCursor(cursor, DayOutcome.ERROR, at, message)
                cursors.save(cursor)
                continue
            }
            val skipped = emptyDayOutcome(document)
            if (skipped != null) {
                onDiscard(date)
                val detail = if (skipped == DayOutcome.ERROR) {
                    "$date: ${document.readErrors.joinToString { "${it.type}: ${it.message}" }}"
                } else {
                    null
                }
                cursor = advanceCursor(cursor, skipped, at, detail)
                cursors.save(cursor)
                progress(cursor, "reading")
                continue
            }
            progress(cursor, "uploading")
            val stored = try {
                upload(date, document.encode())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                cursors.save(cursor)
                return BackfillRunResult(
                    success = false,
                    retry = true,
                    message = "$date stayed on this phone. ${e.message ?: "Upload stopped."}",
                    cursor = cursor,
                )
            }
            if (!stored.success) {
                val message = "$date: ${stored.error ?: "Upload failed"}"
                if (stored.transient) {
                    cursor = cursor.copy(updatedAt = at, errors = (cursor.errors + message).takeLast(BACKFILL_ERROR_LIMIT))
                    cursors.save(cursor)
                    return BackfillRunResult(
                        success = false,
                        retry = true,
                        message = message,
                        cursor = cursor,
                    )
                }
                cursor = advanceCursor(cursor, DayOutcome.ERROR, at, message)
                cursors.save(cursor)
                progress(cursor, "uploading")
                continue
            }
            onUploaded(date)
            cursor = advanceCursor(cursor, DayOutcome.UPLOADED, at)
            cursors.save(cursor)
            progress(cursor, "uploading")
        }
        return finish(cursor, at, emptyNote = null)
    }

    private suspend fun finish(
        cursor: BackfillCursor,
        at: String,
        emptyNote: String?,
    ): BackfillRunResult {
        var current = cursor.copy(currentDate = null, finished = true, updatedAt = at)
        if (!emptyNote.isNullOrBlank() && emptyNote !in current.errors) {
            current = current.copy(errors = (current.errors + emptyNote).takeLast(BACKFILL_ERROR_LIMIT))
        }
        cursors.save(current)
        progress(current, "done")
        return BackfillRunResult(success = true, retry = false, message = emptyNote ?: summaryMessage(current), cursor = current)
    }

    private suspend fun progress(cursor: BackfillCursor, phase: String) {
        onProgress(
            BackfillProgress(
                currentDate = cursor.currentDate,
                doneDays = cursor.doneDays,
                totalDays = cursor.totalDays,
                uploaded = cursor.uploaded,
                emptyDays = cursor.emptyDays,
                phase = phase,
                alreadySent = cursor.alreadySent,
            ),
        )
    }
}
