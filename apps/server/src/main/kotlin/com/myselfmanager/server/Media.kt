package com.myselfmanager.server

import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.relativeTo

/**
 * Where a space's files are kept, by their content: `<module>/<space>/<sha256>`. On the server,
 * an S3 bucket ([S3MediaStore], MinIO in the stack); in the tests, a folder ([FolderMediaStore]).
 */
interface MediaStore {
    /** Kept once: a file already there stays as it is (it has the same content). */
    fun put(key: MediaKey, bytes: ByteArray)

    /** The file, or null when it is gone. */
    fun open(key: MediaKey): StoredFile?

    /** Deletes everything a space kept; throws when a file stays. */
    fun deleteSpace(module: String, spaceId: String)

    /** Every file kept. */
    fun keys(): List<MediaKey>
}

/** A file's place: `<module>/<space>/<sha256>`, in the store and in the backup alike. */
data class MediaKey(val module: String, val spaceId: String, val sha256: String) {
    init {
        require(sha256.matches(SHA256)) { "Not a SHA-256" }
        checkPart(module)
        checkPart(spaceId)
    }

    val path: String get() = "$module/$spaceId/$sha256"

    companion object {
        private val SHA256 = Regex("[0-9a-f]{64}")

        /** "<module>/<space>/<sha256>" back into a key; null for anything else. */
        fun parse(path: String): MediaKey? {
            val parts = path.split('/')
            if (parts.size != 3) return null
            return runCatching { MediaKey(parts[0], parts[1], parts[2]) }.getOrNull()
        }

        /** The key of [file], kept in a folder at [root]; null for any other file. */
        fun at(root: Path, file: Path): MediaKey? = parse(file.relativeTo(root).toString().replace('\\', '/'))
    }
}

/** A kept file: its [size], and its bytes when [open]ed (the caller closes the stream). */
class StoredFile(val size: Long, val open: () -> InputStream)

/** A folder: `<root>/<module>/<space>/<sha256>`, written whole or not at all. */
class FolderMediaStore(private val root: Path) : MediaStore {
    override fun put(key: MediaKey, bytes: ByteArray) {
        val target = root.resolve(key.path)
        if (Files.exists(target)) return
        writeWhole(target, bytes.inputStream())
    }

    override fun open(key: MediaKey): StoredFile? {
        val file = root.resolve(key.path).takeIf { Files.isRegularFile(it) } ?: return null
        return StoredFile(Files.size(file)) { Files.newInputStream(file) }
    }

    override fun deleteSpace(module: String, spaceId: String) {
        val folder = root.resolve(checkPart(module)).resolve(checkPart(spaceId)).toFile()
        if (folder.isDirectory) check(folder.deleteRecursively()) { "Some files of $module/$spaceId were not deleted" }
    }

    override fun keys(): List<MediaKey> = filesUnder(root).mapNotNull { MediaKey.at(root, it) }
}

/** Every file in [root] and the folders in it; none when there is no [root]. */
internal fun filesUnder(root: Path): List<Path> =
    if (!Files.isDirectory(root)) emptyList() else Files.walk(root).use { paths -> paths.filter { Files.isRegularFile(it) }.toList() }

/** A module's or a space's part of a file's path: one name, never a way out of its folder. */
internal fun checkPart(part: String): String {
    require(part.isNotEmpty() && part.none { it == '/' || it == '\\' } && part != "." && part != "..") { "Bad path part" }
    return part
}

/** [content] to [target], through a temporary file beside it: never half a file. */
internal fun writeWhole(target: Path, content: InputStream) {
    Files.createDirectories(target.parent)
    val tmp = Files.createTempFile(target.parent, ".upload-", ".tmp")
    try {
        content.use { Files.copy(it, tmp, StandardCopyOption.REPLACE_EXISTING) }
        Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(tmp)
    }
}

/** What a space may keep, and how large. */
object MediaRules {
    const val MAX_BYTES = 25 * 1024 * 1024

    val TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/heic", "application/pdf")
}
