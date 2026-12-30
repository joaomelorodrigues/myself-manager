package com.myselfmanager.server

import kotlinx.coroutines.CoroutineScope
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes

/**
 * The files beside the databases' dumps, in [dir] (`BACKUP_DIR/media/<module>/<space>/<sha256>`):
 * the object store is in the stack's own data, which the dumps don't cover.
 *
 * - [copy], every night: what is new in the store comes down, and what was damaged here comes
 *   again; a file the store no longer has stays [keep] more, and as long as a dump that still
 *   knows it, then goes.
 * - [restore], at start: a file the database knows that the store lost (a new, empty store, after
 *   a restore from the dumps) goes back up from here.
 */
class MediaBackup(
    private val store: MediaStore,
    private val dir: Path,
    private val keep: Duration,
    private val clock: () -> Instant = Instant::now,
) {
    private val log = LoggerFactory.getLogger(MediaBackup::class.java)

    data class Copied(val copied: Int, val removed: Int)

    fun copy(): Copied {
        val now = clock()
        val kept = store.keys().toSet()
        var copied = 0
        kept.forEach { key ->
            // One file that can't be read or written doesn't keep the others from being copied.
            try {
                if (copy(key, now)) copied++
            } catch (e: Exception) {
                log.error("{} was not copied", key.path, e)
            }
        }
        var removed = 0
        val cutoff = listOfNotNull(now.minus(keep), oldestDump()?.minus(Duration.ofDays(1))).min()
        filesUnder(dir).forEach { file ->
            val key = MediaKey.at(dir, file)
            if (key !in kept && Files.getLastModifiedTime(file).toInstant().isBefore(cutoff)) {
                Files.delete(file)
                removed++
            }
        }
        removeEmptyFolders()
        return Copied(copied, removed)
    }

    /** [key]'s file from the store, unless a whole one is here already; whether it was copied. */
    private fun copy(key: MediaKey, now: Instant): Boolean {
        val target = dir.resolve(key.path)
        val here = Files.isRegularFile(target) && runCatching { target.readBytes().isOf(key) }.getOrDefault(false)
        if (!here) {
            val bytes = store.open(key)?.open()?.use { it.readBytes() } ?: return false
            check(bytes.isOf(key)) { "It is damaged in the store" }
            writeWhole(target, bytes.inputStream())
        }
        // Seen in the store tonight: a file that isn't any more is counted from its last night.
        Files.setLastModifiedTime(target, FileTime.from(now))
        return !here
    }

    /** When the oldest dump beside [dir] was made: it may still know what went since. */
    private fun oldestDump(): Instant? = dir.toAbsolutePath().parent.takeIf { it.isDirectory() }
        ?.listDirectoryEntries("myself-manager-*.sql.gz")?.minOfOrNull { Files.getLastModifiedTime(it).toInstant() }

    /** Runs [copy] every day at [at] in [zone], with the daily copy of the spaces. */
    fun schedule(scope: CoroutineScope, at: LocalTime, zone: ZoneId) = scope.daily(at, zone, clock) {
        runCatching { copy() }
            .onSuccess { log.info("Files to {}: {} copied, {} removed", dir, it.copied, it.removed) }
            .onFailure { log.error("The copy of the files failed", it) }
    }

    /** Each of [known] the store doesn't have, put back from the copy when it has it: how many. */
    fun restore(known: List<MediaKey>): Int {
        // One listing of the store, not a question per file.
        val kept = store.keys().toSet()
        var restored = 0
        known.forEach { key ->
            if (key in kept) return@forEach
            val file = dir.resolve(key.path).takeIf { Files.isRegularFile(it) } ?: return@forEach
            val bytes = runCatching { file.readBytes() }.getOrNull()
            if (bytes == null || !bytes.isOf(key)) {
                log.error("{} is damaged in the copy: not put back", key.path)
                return@forEach
            }
            store.put(key, bytes)
            restored++
        }
        if (restored > 0) log.info("Put {} files back from {}", restored, dir)
        return restored
    }

    /** A file is named by its content, so its bytes say whether it is whole. */
    private fun ByteArray.isOf(key: MediaKey) = Store.sha256(this) == key.sha256

    private fun removeEmptyFolders() {
        if (!Files.isDirectory(dir)) return
        dir.listDirectoryEntries().filter { it.isDirectory() }.forEach { module ->
            module.listDirectoryEntries().filter { it.isDirectory() && it.listDirectoryEntries().isEmpty() }.forEach(Files::delete)
            if (module.listDirectoryEntries().isEmpty()) Files.delete(module)
        }
    }
}
