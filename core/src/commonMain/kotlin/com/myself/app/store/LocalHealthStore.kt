package com.myself.app.store

import com.myself.app.backfill.BackfillCursor
import com.myself.app.export.healthFileName
import com.myself.app.migration.LegacySyncTexts
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.length
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path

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
    /** The module the line is about ("Health", "Workout"); null for a run with nothing to do, or from older builds. */
    val module: String? = null,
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
class LocalHealthStore(private val root: Path) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()
    private val queueDir = root / "health-queue"
    private val ledgerFile = root / "upload-ledger.json"
    private val logFile = root / "sync-log.json"
    private val snapshotFile = root / "sync-snapshot.json"
    private val backfillFile = root / "backfill-cursor.json"

    fun writeDay(date: LocalDate, body: String): Path = synchronized(lock) {
        queueDir.mkdirs()
        val file = queueDir / healthFileName(date)
        file.writeText(body)
        file
    }

    fun existingFile(date: LocalDate): Path? = synchronized(lock) { existingFileLocked(date) }

    fun deleteDayFile(date: LocalDate) {
        synchronized(lock) {
            (queueDir / healthFileName(date)).delete()
        }
    }

    fun readLedger(): LedgerFile = synchronized(lock) { readLedgerLocked() }

    fun pendingDates(): Set<LocalDate> = synchronized(lock) {
        readLedgerLocked().days
            .filterValues { it.status == STATUS_PENDING }
            .keys
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .toSet()
    }

    fun markPending(date: LocalDate, at: String, error: String?) {
        synchronized(lock) {
            updateDay(date, DayLedgerEntry(STATUS_PENDING, at, error, existingFileLocked(date)?.length()))
        }
    }

    fun markUploaded(date: LocalDate, at: String, bytes: Long) {
        synchronized(lock) {
            updateDay(date, DayLedgerEntry(STATUS_UPLOADED, at, null, bytes))
        }
    }

    /**
     * Days a backfill found already on the NAS: recorded as uploaded without sending
     * them again. One ledger write for the whole batch.
     */
    fun markOnNas(dates: Collection<LocalDate>, at: String) {
        if (dates.isEmpty()) return
        synchronized(lock) {
            val days = readLedgerLocked().days.toMutableMap()
            for (date in dates) {
                val key = date.toString()
                val bytes = days[key]?.takeIf { it.status == STATUS_UPLOADED }?.bytes
                days[key] = DayLedgerEntry(STATUS_UPLOADED, at, null, bytes)
            }
            write(ledgerFile, LedgerFile(days))
        }
    }

    fun markReadFailed(date: LocalDate, at: String, error: String) {
        synchronized(lock) {
            updateDay(date, DayLedgerEntry(STATUS_READ_FAILED, at, error, null))
        }
    }

    fun snapshot(): SyncSnapshot = synchronized(lock) { snapshotLocked() }

    fun recordSuccess(at: String) {
        synchronized(lock) {
            write(snapshotFile, SyncSnapshot(lastSuccessAt = at, lastError = null, lastErrorAt = null))
        }
    }

    /**
     * A NAS sign-in just worked, so the last error no longer describes the NAS.
     * The last success time stays; a later failure is recorded again as usual.
     */
    fun clearError() {
        synchronized(lock) {
            val previous = snapshotLocked()
            if (previous.lastError == null && previous.lastErrorAt == null) return@synchronized
            write(snapshotFile, SyncSnapshot(lastSuccessAt = previous.lastSuccessAt, lastError = null, lastErrorAt = null))
        }
    }

    fun recordError(at: String, message: String) {
        synchronized(lock) {
            val previous = snapshotLocked()
            write(
                snapshotFile,
                SyncSnapshot(
                    lastSuccessAt = previous.lastSuccessAt,
                    lastError = message,
                    lastErrorAt = at,
                ),
            )
        }
    }

    /** Newest first, keeping the last [LOG_LIMIT] lines of each module (a busy one does not push out the others'). */
    fun appendLog(entry: SyncLogEntry) {
        synchronized(lock) {
            val kept = mutableMapOf<String?, Int>()
            val entries = (listOf(entry) + readLogLocked()).filter { line ->
                val count = kept.getOrElse(line.module) { 0 } + 1
                kept[line.module] = count
                count <= LOG_LIMIT
            }
            write(logFile, SyncLogFile(entries))
        }
        _logChanges.update { it + 1 }
    }

    fun log(): List<SyncLogEntry> = synchronized(lock) { readLogLocked() }

    /** [module]'s lines (its name, as the log has it), newest first. */
    fun log(module: String): List<SyncLogEntry> = log().filter { it.module == module }

    /** Drops [module]'s lines from the log. The success and error snapshot is left as it is. */
    fun clearLog(module: String) {
        synchronized(lock) {
            write(logFile, SyncLogFile(readLogLocked().filterNot { it.module == module }))
        }
        _logChanges.update { it + 1 }
    }

    fun readBackfill(): BackfillCursor? = synchronized(lock) {
        if (!backfillFile.isFile) return@synchronized null
        try {
            json.decodeFromString<BackfillCursor>(backfillFile.readText())
        } catch (_: Exception) {
            null
        }
    }

    fun writeBackfill(cursor: BackfillCursor) {
        synchronized(lock) {
            write(backfillFile, cursor)
        }
    }

    // The helpers below expect the caller to hold [lock].

    private fun existingFileLocked(date: LocalDate): Path? {
        val file = queueDir / healthFileName(date)
        return file.takeIf { it.isFile }
    }

    private fun readLedgerLocked(): LedgerFile = read(ledgerFile, LedgerFile())

    /** An error saved in Portuguese by an older version reads back in English ([LegacySyncTexts]). */
    private fun snapshotLocked(): SyncSnapshot =
        read(snapshotFile, SyncSnapshot()).let { it.copy(lastError = it.lastError?.let(LegacySyncTexts::inEnglish)) }

    private fun readLogLocked(): List<SyncLogEntry> =
        read(logFile, SyncLogFile()).entries.map { it.copy(message = LegacySyncTexts.inEnglish(it.message)) }

    private fun updateDay(date: LocalDate, entry: DayLedgerEntry) {
        val current = readLedgerLocked()
        write(ledgerFile, LedgerFile(current.days + (date.toString() to entry)))
    }

    private inline fun <reified T> read(file: Path, fallback: T): T {
        if (!file.isFile) return fallback
        return try {
            json.decodeFromString(file.readText())
        } catch (_: Exception) {
            fallback
        }
    }

    private inline fun <reified T> write(file: Path, value: T) {
        root.mkdirs()
        val text = json.encodeToString(value)
        val tmp = (file.parent ?: root) / (file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    companion object {
        const val STATUS_PENDING = "pending"
        const val STATUS_UPLOADED = "uploaded"
        const val STATUS_READ_FAILED = "read_failed"
        const val LOG_LIMIT = 50
        private val _logChanges = MutableStateFlow(0)

        /** Ticks on every line written or cleared, so a module's history shows a sync in the background. */
        val logChanges: StateFlow<Int> = _logChanges.asStateFlow()
    }
}
