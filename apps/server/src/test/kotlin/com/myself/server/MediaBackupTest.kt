package com.myself.server

import java.nio.file.Files
import java.time.Duration
import java.time.Instant
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaBackupTest {
    private val root = Files.createTempDirectory("media-backup")
    private val backupDir = root.resolve("backups/media")
    private var now = Instant.parse("2026-12-14T03:30:00Z")

    private fun key(space: String, byte: Int) = MediaKey("meals", space, Store.sha256(byteArrayOf(byte.toByte())))

    @Test
    fun theCopyTakesWhatIsNewAndKeepsWhatWentForAWhile() {
        val store = FolderMediaStore(root.resolve("store"))
        val backup = MediaBackup(store, backupDir, Duration.ofDays(14)) { now }
        val photo = key("home", 1)
        val pdf = key("away", 2)
        store.put(photo, byteArrayOf(1))
        store.put(pdf, byteArrayOf(2))

        assertEquals(MediaBackup.Copied(copied = 2, removed = 0), backup.copy())
        assertContentEquals(byteArrayOf(1), backupDir.resolve(photo.path).readBytes())
        // Each file once.
        now = now.plus(Duration.ofDays(1))
        assertEquals(MediaBackup.Copied(copied = 0, removed = 0), backup.copy())

        // A space that went: its files stay as long as the dumps that still know them.
        store.deleteSpace("meals", "away")
        now = now.plus(Duration.ofDays(13))
        assertEquals(MediaBackup.Copied(copied = 0, removed = 0), backup.copy())
        assertTrue(backupDir.resolve(pdf.path).exists())
        now = now.plus(Duration.ofDays(2))
        assertEquals(MediaBackup.Copied(copied = 0, removed = 1), backup.copy())
        assertFalse(backupDir.resolve(pdf.path).exists())
        assertFalse(backupDir.resolve("meals/away").exists())
        // What is still in the store stays, however old.
        assertTrue(backupDir.resolve(photo.path).exists())
    }

    @Test
    fun aStoreThatLostItsFilesGetsThemBackFromTheCopy() {
        val before = FolderMediaStore(root.resolve("store"))
        val photo = key("home", 1)
        before.put(photo, byteArrayOf(1))
        MediaBackup(before, backupDir, Duration.ofDays(14)) { now }.copy()

        // A new, empty store, after the databases came back from a dump.
        val after = FolderMediaStore(root.resolve("new-store"))
        val neverCopied = key("home", 3)
        assertEquals(1, MediaBackup(after, backupDir, Duration.ofDays(14)) { now }.restore(listOf(photo, neverCopied)))
        assertContentEquals(byteArrayOf(1), after.open(photo)!!.open().use { it.readBytes() })
        assertNull(after.open(neverCopied))
        // Nothing missing: nothing to do.
        assertEquals(0, MediaBackup(after, backupDir, Duration.ofDays(14)) { now }.restore(listOf(photo)))
    }

    @Test
    fun aDamagedCopyIsNeverPutBackAndIsCopiedAgain() {
        val store = FolderMediaStore(root.resolve("store"))
        val photo = key("home", 1)
        store.put(photo, byteArrayOf(1))
        val backup = MediaBackup(store, backupDir, Duration.ofDays(14)) { now }
        backup.copy()
        backupDir.resolve(photo.path).writeBytes(byteArrayOf(9))

        val empty = FolderMediaStore(root.resolve("new-store"))
        assertEquals(0, MediaBackup(empty, backupDir, Duration.ofDays(14)) { now }.restore(listOf(photo)))
        assertNull(empty.open(photo))

        assertEquals(1, backup.copy().copied)
        assertContentEquals(byteArrayOf(1), backupDir.resolve(photo.path).readBytes())
    }
}
