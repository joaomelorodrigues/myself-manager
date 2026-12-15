package com.myself.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.FileTime
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.readBytes
import kotlin.io.path.relativeTo

/**
 * The files beside the databases' dumps, in [dir] (`BACKUP_DIR/media/<module>/<space>/<sha256>`):
 * the object store is in the stack's own data, which the dumps don't cover.
 *
 * - [copy], every night: what is new in the store comes down; a file the store no longer has
 *   stays [keep] more (as long as the dumps that still know it), then goes.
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
            if (!Files.isRegularFile(target)) {
                val file = store.open(key) ?: return@forEach
                writeWhole(target, file.open())
                copied++
            }
            // Seen in the store tonight: a file that isn't any more is counted from its last night.
            Files.setLastModifiedTime(target, FileTime.from(now))
        }
        var removed = 0
        val cutoff = now.minus(keep)
        files().forEach { file ->
            val key = MediaKey.parse(file.relativeTo(dir).toString().replace('\\', '/'))
            if (key !in kept && Files.getLastModifiedTime(file).toInstant().isBefore(cutoff)) {
                Files.delete(file)
                removed++
            }
        }
        removeEmptyFolders()
        return Copied(copied, removed)
    }

    /** Runs [copy] every day at [at] in [zone], with the daily copy of the spaces. */
    fun schedule(scope: CoroutineScope, at: LocalTime, zone: ZoneId) = scope.launch(Dispatchers.IO) {
        while (isActive) {
            val now = ZonedDateTime.ofInstant(clock(), zone)
            var next = now.with(at)
            if (!next.isAfter(now)) next = next.plusDays(1)
            delay(Duration.between(now, next).toMillis())
            runCatching { copy() }
                .onSuccess { log.info("Files to {}: {} copied, {} removed", dir, it.copied, it.removed) }
                .onFailure { log.error("The copy of the files failed", it) }
        }
    }

    /** Each of [known] the store doesn't have, put back from the copy when it has it: how many. */
    fun restore(known: List<MediaKey>): Int {
        var restored = 0
        known.forEach { key ->
            if (store.open(key) != null) return@forEach
            val file = dir.resolve(key.path).takeIf { Files.isRegularFile(it) } ?: return@forEach
            store.put(key, file.readBytes())
            restored++
        }
        if (restored > 0) log.info("Put {} files back from {}", restored, dir)
        return restored
    }

    private fun files(): List<Path> {
        if (!Files.isDirectory(dir)) return emptyList()
        return Files.walk(dir).use { paths -> paths.filter { Files.isRegularFile(it) }.toList() }
    }

    private fun removeEmptyFolders() {
        if (!Files.isDirectory(dir)) return
        dir.listDirectoryEntries().filter { it.isDirectory() }.forEach { module ->
            module.listDirectoryEntries().filter { it.isDirectory() && it.listDirectoryEntries().isEmpty() }.forEach(Files::delete)
            if (module.listDirectoryEntries().isEmpty()) Files.delete(module)
        }
    }
}
