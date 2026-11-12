package com.myself.app.backfill

import com.myself.app.export.HealthDayDocument
import com.myself.app.export.encode
import com.myself.app.export.healthFileName
import com.myself.app.health.HealthPermissionException
import com.myself.app.health.HealthQuota
import com.myself.app.platform.isAfter
import com.myself.app.platform.plusDays
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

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
 * [nasNames] is the NAS folder as listed once at the start of the run. A day whose
 * file is already there is neither read nor uploaded (see [alreadyOnNas]): it is
 * handed to [onAlreadyOnNas] and counted in [BackfillCursor.alreadyOnNas]. Yesterday
 * and the days in [pendingDays] are always sent. A null [nasNames] (the listing
 * failed) sends every day.
 */
class HistoryBackfill(
    private val cursors: BackfillCursorStore,
    private val readDay: suspend (LocalDate, Set<String>) -> HealthDayDocument,
    private val upload: suspend (fileName: String, bytes: ByteArray) -> DayUpload,
    private val onFileWritten: (LocalDate, String) -> Unit = { _, _ -> },
    private val onUploaded: (LocalDate) -> Unit = {},
    private val onDiscard: (LocalDate) -> Unit = {},
    private val onProgress: suspend (BackfillProgress) -> Unit = {},
    private val allTypes: Set<String>,
    private val nasNames: Set<String>? = null,
    private val pendingDays: Set<LocalDate> = emptySet(),
    private val onAlreadyOnNas: (List<LocalDate>) -> Unit = {},
) {
    private val summaryJson = Json {
        prettyPrint = true
        encodeDefaults = true
        explicitNulls = true
    }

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
        fun onNas(date: LocalDate): Boolean =
            nasNames != null && alreadyOnNas(date, nasNames, today, pendingDays)
        while (!LocalDate.parse(cursor.nextDate).isAfter(end)) {
            val date = LocalDate.parse(cursor.nextDate)
            if (onNas(date)) {
                // A run of days already on the NAS: one ledger write and one cursor save.
                val run = mutableListOf(date)
                var next = date.plusDays(1)
                while (!next.isAfter(end) && onNas(next)) {
                    run += next
                    next = next.plusDays(1)
                }
                onAlreadyOnNas(run)
                cursor = skipOnNas(cursor, run.size, at)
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
            val body = document.encode()
            onFileWritten(date, body)
            progress(cursor, "uploading")
            val stored = try {
                upload(healthFileName(date), body.encodeToByteArray())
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
        var current = cursor.copy(currentDate = null, updatedAt = at)
        if (!emptyNote.isNullOrBlank() && emptyNote !in current.errors) {
            current = current.copy(errors = (current.errors + emptyNote).takeLast(BACKFILL_ERROR_LIMIT))
        }
        progress(current, "summary")
        val payload = summaryJson.encodeToString(summaryFrom(current, at))
        val stored = try {
            upload(BACKFILL_SUMMARY_NAME, payload.encodeToByteArray())
        } catch (e: CancellationException) {
            cursors.save(current)
            throw e
        } catch (e: Exception) {
            cursors.save(current.copy(summaryUploaded = false))
            return BackfillRunResult(false, true, e.message ?: "Could not upload the history summary.", current)
        }
        if (!stored.success) {
            cursors.save(current.copy(summaryUploaded = false, updatedAt = at))
            return BackfillRunResult(
                success = false,
                retry = stored.transient,
                message = stored.error ?: "Could not upload backfill_summary.json.",
                cursor = current,
            )
        }
        current = current.copy(finished = true, summaryUploaded = true, updatedAt = at)
        cursors.save(current)
        progress(current, "done")
        val message = emptyNote ?: summaryMessage(current)
        return BackfillRunResult(success = true, retry = false, message = message, cursor = current)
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
                alreadyOnNas = cursor.alreadyOnNas,
            ),
        )
    }
}
