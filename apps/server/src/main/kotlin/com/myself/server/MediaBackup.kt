package com.myself.server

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
 *   again; a file the store no longer has stays [keep] more (as long as the dumps that still know
 *   it), then goes.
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
            val target = dir.resolve(key.path)
            if (!Files.isRegularFile(target) || !target.readBytes().isOf(key)) {
                val bytes = store.open(key)?.open()?.use { it.readBytes() } ?: return@forEach
                if (!bytes.isOf(key)) {
                    log.error("{} is damaged in the store: not copied", key.path)
                    return@forEach
                }
                writeWhole(target, bytes.inputStream())
                copied++
            }
            // Seen in the store tonight: a file that isn't any more is counted from its last night.
            Files.setLastModifiedTime(target, FileTime.from(now))
        }
        var removed = 0
        val cutoff = now.minus(keep)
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
            val bytes = file.readBytes()
            if (!bytes.isOf(key)) {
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
