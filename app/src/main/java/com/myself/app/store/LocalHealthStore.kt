package com.myself.app.store

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.myself.app.backfill.BackfillCursor
import com.myself.app.export.healthFileName
import java.io.File
import java.time.LocalDate

@Serializable
data class DayLedgerEntry(
    val status: String,
    val updatedAt: String,
    val error: String? = null,
    val bytes: Long? = null,
)

@Serializable
data class LedgerFile(
    val days: Map<String, DayLedgerEntry> = emptyMap(),
)

@Serializable
data class SyncLogEntry(
    val at: String,
    val kind: String,
    val success: Boolean,
    val message: String,
    val uploaded: List<String> = emptyList(),
    val queued: List<String> = emptyList(),
)

@Serializable
data class SyncLogFile(
    val entries: List<SyncLogEntry> = emptyList(),
)

@Serializable
data class SyncSnapshot(
    val lastSuccessAt: String? = null,
    val lastError: String? = null,
    val lastErrorAt: String? = null,
)

/**
 * JSON files waiting to upload, plus the ledger of which Lisbon days made it
 * to the NAS. Files stay on disk until an upload is confirmed.
 */
class LocalHealthStore(private val root: File) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    private val queueDir = File(root, "health-queue")
    private val ledgerFile = File(root, "upload-ledger.json")
    private val logFile = File(root, "sync-log.json")
    private val snapshotFile = File(root, "sync-snapshot.json")
    private val backfillFile = File(root, "backfill-cursor.json")

    @Synchronized
    fun writeDay(date: LocalDate, body: String): File {
        queueDir.mkdirs()
        val file = File(queueDir, healthFileName(date))
        file.writeText(body, Charsets.UTF_8)
        return file
    }

    @Synchronized
    fun existingFile(date: LocalDate): File? {
        val file = File(queueDir, healthFileName(date))
        return file.takeIf { it.isFile }
    }

    @Synchronized
    fun deleteDayFile(date: LocalDate) {
        File(queueDir, healthFileName(date)).delete()
    }

    @Synchronized
    fun readLedger(): LedgerFile = read(ledgerFile, LedgerFile())

    @Synchronized
    fun pendingDates(): Set<LocalDate> =
        readLedger().days
            .filterValues { it.status == STATUS_PENDING }
            .keys
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .toSet()

    @Synchronized
    fun markPending(date: LocalDate, at: String, error: String?) {
        updateDay(date, DayLedgerEntry(STATUS_PENDING, at, error, existingFile(date)?.length()))
    }

    @Synchronized
    fun markUploaded(date: LocalDate, at: String, bytes: Long) {
        updateDay(date, DayLedgerEntry(STATUS_UPLOADED, at, null, bytes))
    }

    @Synchronized
    fun markReadFailed(date: LocalDate, at: String, error: String) {
        updateDay(date, DayLedgerEntry(STATUS_READ_FAILED, at, error, null))
    }

    @Synchronized
    fun snapshot(): SyncSnapshot = read(snapshotFile, SyncSnapshot())

    @Synchronized
    fun recordSuccess(at: String) {
        write(snapshotFile, SyncSnapshot(lastSuccessAt = at, lastError = null, lastErrorAt = null))
    }

    @Synchronized
    fun recordError(at: String, message: String) {
        val previous = snapshot()
        write(
            snapshotFile,
            SyncSnapshot(
                lastSuccessAt = previous.lastSuccessAt,
                lastError = message,
                lastErrorAt = at,
            ),
        )
    }

    @Synchronized
    fun appendLog(entry: SyncLogEntry) {
        val current = read(logFile, SyncLogFile())
        val entries = (listOf(entry) + current.entries).take(LOG_LIMIT)
        write(logFile, SyncLogFile(entries))
    }

    @Synchronized
    fun log(): List<SyncLogEntry> = read(logFile, SyncLogFile()).entries

    /** Drops the recent-sync list. The success and error snapshot is left as it is. */
    @Synchronized
    fun clearLog() {
        write(logFile, SyncLogFile())
    }

    @Synchronized
    fun readBackfill(): BackfillCursor? {
        if (!backfillFile.isFile) return null
        return try {
            json.decodeFromString<BackfillCursor>(backfillFile.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun writeBackfill(cursor: BackfillCursor) {
        write(backfillFile, cursor)
    }

    private fun updateDay(date: LocalDate, entry: DayLedgerEntry) {
        val current = readLedger()
        write(ledgerFile, LedgerFile(current.days + (date.toString() to entry)))
    }

    private inline fun <reified T> read(file: File, fallback: T): T {
        if (!file.isFile) return fallback
        return try {
            json.decodeFromString(file.readText(Charsets.UTF_8))
        } catch (_: Exception) {
            fallback
        }
    }

    private inline fun <reified T> write(file: File, value: T) {
        root.mkdirs()
        val text = json.encodeToString(value)
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_UPLOADED = "uploaded"
        const val STATUS_READ_FAILED = "read_failed"
        const val LOG_LIMIT = 50
    }
}
