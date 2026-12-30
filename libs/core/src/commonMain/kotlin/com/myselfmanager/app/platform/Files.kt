package com.myselfmanager.app.platform

import okio.FileSystem
import okio.IOException
import okio.Path

/**
 * `java.io.File`-shaped helpers on okio [Path], so code that used `File(root, "x")`
 * ports to `root / "x"` and keeps calling `exists()`, `readText()`, `writeText()`…
 *
 * All helpers use [fileSystem], which tests can swap for `okio.fakefilesystem.FakeFileSystem`.
 */
var fileSystem: FileSystem = systemFileSystem

expect val systemFileSystem: FileSystem

fun Path.exists(): Boolean = fileSystem.exists(this)

val Path.isFile: Boolean
    get() = fileSystem.metadataOrNull(this)?.isRegularFile == true

val Path.isDirectory: Boolean
    get() = fileSystem.metadataOrNull(this)?.isDirectory == true

/** Like `File.mkdirs()`: true when the directory now exists. */
fun Path.mkdirs(): Boolean = try {
    fileSystem.createDirectories(this)
    true
} catch (_: IOException) {
    isDirectory
}

fun Path.readText(): String = fileSystem.read(this) { readUtf8() }

fun Path.readBytes(): ByteArray = fileSystem.read(this) { readByteArray() }

/** Like `File.writeText`: the parent directory must already exist. */
fun Path.writeText(text: String) {
    fileSystem.write(this) { writeUtf8(text) }
}

fun Path.writeBytes(bytes: ByteArray) {
    fileSystem.write(this) { write(bytes) }
}

/** Like `File.delete()`: false when nothing was deleted. */
fun Path.delete(): Boolean {
    if (!exists()) return false
    return try {
        fileSystem.delete(this)
        true
    } catch (_: IOException) {
        false
    }
}

fun Path.deleteRecursively(): Boolean = try {
    fileSystem.deleteRecursively(this)
    true
} catch (_: IOException) {
    false
}

/** Like `File.listFiles()`: null when this is not a readable directory. */
fun Path.listFiles(): List<Path>? = fileSystem.listOrNull(this)

/** Size in bytes, 0 when missing (like `File.length()`). */
fun Path.length(): Long = fileSystem.metadataOrNull(this)?.size ?: 0L

/** Last modified time in epoch millis, 0 when unknown (like `File.lastModified()`). */
fun Path.lastModified(): Long = fileSystem.metadataOrNull(this)?.lastModifiedAtMillis ?: 0L

/** Atomic move where the platform allows it (like `File.renameTo`). */
fun Path.renameTo(target: Path): Boolean = try {
    fileSystem.atomicMove(this, target)
    true
} catch (_: IOException) {
    false
}

/**
 * Writes [text] to a `.tmp` beside this file, then renames it over the file, so nothing ever reads
 * half a file; where the rename fails, the file is written directly. Its folder is made first.
 */
fun Path.writeTextAtomically(text: String) {
    val folder = checkNotNull(parent) { "$this has no folder" }
    folder.mkdirs()
    val tmp = folder / "$name.tmp"
    tmp.writeText(text)
    if (!tmp.renameTo(this)) {
        writeText(text)
        tmp.delete()
    }
}

val Path.extension: String
    get() = name.substringAfterLast('.', "")
