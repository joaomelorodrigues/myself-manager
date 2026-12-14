package com.myself.server

import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

/**
 * Where a space's files are kept, by their content. Behind an interface so a store other than a
 * folder (S3) could take its place.
 */
interface MediaStore {
    fun put(module: String, spaceId: String, sha256: String, bytes: ByteArray)

    /** The file, or null when it is gone. */
    fun file(module: String, spaceId: String, sha256: String): File?

    /** Everything a deleted space kept. */
    fun deleteSpace(module: String, spaceId: String)
}

/** A folder: `<root>/<module>/<space>/<sha256>`, written whole or not at all. */
class FolderMediaStore(private val root: Path) : MediaStore {
    override fun put(module: String, spaceId: String, sha256: String, bytes: ByteArray) {
        val target = path(module, spaceId, sha256)
        if (Files.exists(target)) return
        Files.createDirectories(target.parent)
        val tmp = Files.createTempFile(target.parent, ".upload-", ".tmp")
        try {
            Files.write(tmp, bytes)
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            Files.deleteIfExists(tmp)
        }
    }

    override fun file(module: String, spaceId: String, sha256: String): File? =
        path(module, spaceId, sha256).toFile().takeIf { it.isFile }

    override fun deleteSpace(module: String, spaceId: String) {
        val folder = root.resolve(safe(module)).resolve(safe(spaceId)).toFile()
        if (folder.isDirectory) folder.deleteRecursively()
    }

    private fun path(module: String, spaceId: String, sha256: String): Path {
        require(sha256.matches(Regex("[0-9a-f]{64}"))) { "Not a SHA-256" }
        return root.resolve(safe(module)).resolve(safe(spaceId)).resolve(sha256)
    }

    private fun safe(part: String): String {
        require(part.isNotEmpty() && part.none { it == '/' || it == '\\' } && part != "." && part != "..") { "Bad path part" }
        return part
    }
}

/** What a space may keep, and how large. */
object MediaRules {
    const val MAX_BYTES = 25 * 1024 * 1024

    val TYPES = setOf("image/jpeg", "image/png", "image/webp", "image/gif", "image/heic", "application/pdf")
}
