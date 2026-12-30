package com.myselfmanager.app.store

import com.myselfmanager.app.backfill.BackfillCursor
import com.myselfmanager.app.export.healthFileName
import com.myselfmanager.app.migration.LegacySyncTexts
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.length
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.platform.renameTo
import com.myselfmanager.app.platform.writeText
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
import com.myselfmanager.app.platform.writeTextAtomically
import com.myselfmanager.app.platform.isoDateOrNull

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

/**
 * Health's days an older version left waiting as files, the ledger of which Lisbon days reached
 * the server, the modules' sync history and the backfill's cursor. A day's file stays on disk
 * until the server has it.
 */
class LocalHealthStore(private val root: Path) {
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()
    private val queueDir = root / "health-queue"
    private val ledgerFile = root / "upload-ledger.json"
    private val logFile = root / "sync-log.json"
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

    /** Takes a day's file that can't be read out of the queue without deleting it (`….json.unreadable`). */
    fun setAside(date: LocalDate) {
        synchronized(lock) {
            val file = queueDir / healthFileName(date)
            file.renameTo(queueDir / "${file.name}.unreadable")
        }
    }

    fun readLedger(): LedgerFile = synchronized(lock) { readLedgerLocked() }

    fun pendingDates(): Set<LocalDate> = synchronized(lock) {
        readLedgerLocked().days
            .filterValues { it.status == STATUS_PENDING }
            .keys
            .mapNotNull { isoDateOrNull(it) }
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

    fun markReadFailed(date: LocalDate, at: String, error: String) {
        synchronized(lock) {
            updateDay(date, DayLedgerEntry(STATUS_READ_FAILED, at, error, null))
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

    /** Drops [module]'s lines from the log. */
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

    /** A line saved in Portuguese by an older version reads back in English ([LegacySyncTexts]). */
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

    private inline fun <reified T> write(file: Path, value: T) = file.writeTextAtomically(json.encodeToString(value))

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
