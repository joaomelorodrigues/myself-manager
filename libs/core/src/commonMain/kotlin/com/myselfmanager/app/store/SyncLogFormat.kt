package com.myselfmanager.app.store

import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.hhmm
import com.myselfmanager.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

enum class SyncLogStatus {
    SUCCESS,
    FAILED,
    PARTIAL,
}

data class SyncLogRow(
    val key: String,
    val timeLabel: String,
    val status: SyncLogStatus,
    val trigger: String,
    val summary: String,
    val detail: String?,
    val count: Int,
    /** The module the line is about, when it says. */
    val module: String? = null,
)

/** English short month names, as `DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH)` printed them. */
private val shortMonths = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
private val uploadedCount = Regex("""Uploaded (\d+)""")
/** "… already sent", or "… already on the NAS" in an older version's lines. */
private val alreadySentCount = Regex("""(\d+) days? (?:was|were) already (?:on the NAS|sent)""")

/**
 * Newest-first log rows for the screen. The stored list is already capped at
 * 50. Consecutive failures with the same kind and message collapse into one
 * row. A backfill stays one row: the summary line, with the date list and any
 * DSM body behind [SyncLogRow.detail].
 */
fun presentSyncLog(entries: List<SyncLogEntry>, today: LocalDate): List<SyncLogRow> {
    val capped = entries.take(LocalHealthStore.LOG_LIMIT)
    val rows = mutableListOf<SyncLogRow>()
    var index = 0
    while (index < capped.size) {
        val entry = capped[index]
        var count = 1
        if (logStatus(entry) == SyncLogStatus.FAILED) {
            var next = index + 1
            while (next < capped.size && sameFailure(entry, capped[next])) {
                count += 1
                next += 1
            }
            index = next
        } else {
            index += 1
        }
        rows += toRow(entry, count, today)
    }
    return rows
}

fun formatSyncTime(iso: String, today: LocalDate): String {
    val zoned = try {
        Instant.parse(iso).toLocalDateTime(LisbonTime.zone)
    } catch (_: Exception) {
        return iso
    }
    val clock = zoned.hhmm()
    val date = zoned.date
    return when (date) {
        today -> "Today $clock"
        today.minusDays(1) -> "Yesterday $clock"
        else -> "${date.day} ${shortMonths[date.month.ordinal]} $clock"
    }
}

fun triggerLabel(kind: String): String = when (kind) {
    "manual" -> "Manual"
    "periodic", "daily", "scheduled" -> "Scheduled"
    "backfill", "history" -> "Backfill"
    else -> kind.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
}

fun logStatus(entry: SyncLogEntry): SyncLogStatus {
    val uploadedSomething = entry.uploaded.isNotEmpty() || mentionedUploads(entry.message) > 0
    val partial = entry.queued.isNotEmpty() ||
        entry.message.contains("Read notes:") ||
        (!entry.success && uploadedSomething)
    if (partial && (entry.success || uploadedSomething)) return SyncLogStatus.PARTIAL
    if (entry.success) return SyncLogStatus.SUCCESS
    return SyncLogStatus.FAILED
}

internal fun logSummary(entry: SyncLogEntry): String {
    val uploaded = entry.uploaded.size
    val queued = entry.queued.size
    if (uploaded > 0 || queued > 0) {
        val counted = when {
            uploaded > 0 && queued == 0 && entry.success && !entry.message.contains("Read notes:") ->
                daysUploaded(uploaded)
            uploaded > 0 && queued > 0 ->
                "${daysUploaded(uploaded)}, $queued still on this phone"
            uploaded > 0 && entry.message.contains("Read notes:") ->
                "${daysUploaded(uploaded)}, some types missing"
            uploaded > 0 ->
                "${daysUploaded(uploaded)}, with errors"
            else -> daysKept(queued)
        }
        // A backfill that found days already sent says how many it left alone.
        val alreadySent = alreadySentCount.find(entry.message)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        return if (alreadySent > 0) "$counted, $alreadySent already sent" else counted
    }
    return headline(entry.message).ifBlank { if (entry.success) "Sync finished" else "Sync failed" }
}

private fun toRow(entry: SyncLogEntry, count: Int, today: LocalDate): SyncLogRow {
    val summary = logSummary(entry)
    return SyncLogRow(
        key = "${entry.at}|${entry.kind}|$count|${entry.message.hashCode()}",
        timeLabel = formatSyncTime(entry.at, today),
        status = logStatus(entry),
        trigger = triggerLabel(entry.kind),
        summary = summary,
        detail = logDetail(entry, summary),
        count = count,
        module = entry.module,
    )
}

private fun sameFailure(left: SyncLogEntry, right: SyncLogEntry): Boolean =
    logStatus(left) == SyncLogStatus.FAILED &&
        logStatus(right) == SyncLogStatus.FAILED &&
        left.kind == right.kind &&
        left.module == right.module &&
        left.message == right.message

private fun logDetail(entry: SyncLogEntry, summary: String): String? {
    val (head, extra) = splitDetail(entry.message)
    val parts = mutableListOf<String>()
    if (head.isNotBlank() && head != summary) parts += head
    if (entry.uploaded.isNotEmpty()) parts += "Uploaded: ${entry.uploaded.joinToString(", ")}"
    if (entry.queued.isNotEmpty()) parts += "Still on this phone: ${entry.queued.joinToString(", ")}"
    if (!extra.isNullOrBlank()) parts += extra
    return parts.joinToString("\n").trim().ifBlank { null }
}

private fun splitDetail(message: String): Pair<String, String?> {
    val markers = listOf(" DSM response:", " Earlier attempt")
    var cut = message.length
    for (marker in markers) {
        val at = message.indexOf(marker)
        if (at in 0 until cut) cut = at
    }
    val head = message.substring(0, cut).trim()
    val tail = message.substring(cut).trim()
    return head to tail.ifBlank { null }
}

private fun headline(message: String): String = splitDetail(message).first

private fun mentionedUploads(message: String): Int =
    uploadedCount.find(message)?.groupValues?.get(1)?.toIntOrNull() ?: 0

private fun daysUploaded(count: Int): String = if (count == 1) "1 day uploaded" else "$count days uploaded"

private fun daysKept(count: Int): String =
    if (count == 1) "1 day still on this phone" else "$count days still on this phone"
