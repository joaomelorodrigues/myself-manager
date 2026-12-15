package com.myself.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** What an imported backup does to a module's NAS on the phone. */
class NasAfterImportTest {
    private val phone = NasSettings(
        baseUrl = "https://nas.example.com:5001",
        username = "alex",
        password = "secret",
        destinationFolder = "/MyHealth",
        trustSelfSigned = true,
        deviceId = "device-1",
    )

    @Test
    fun sameNasAccountKeepsPassword() {
        val after = nasAfterImport(phone, BackupNas("https://nas.example.com:5001/", "Alex", baseFolder = "/Saude"))
        assertEquals("secret", after.password)
        assertEquals("/Saude", after.baseFolder)
    }

    @Test
    fun aBackupFromBeforeTheRenameGivesTheNewBaseFolder() {
        val after = nasAfterImport(phone, BackupNas("https://nas.example.com:5001", "alex", baseFolder = "/share/MyHealth"))
        assertEquals("/share/Myself", after.baseFolder)
        assertEquals("/share/Myself", after.destinationFolder)
    }

    @Test
    fun otherNasAccountDropsPassword() {
        val after = nasAfterImport(phone, BackupNas("https://other.example.com:5001", "sam"))
        assertEquals("", after.password)
        assertEquals("sam", after.username)
        assertFalse(after.isComplete)
    }

    @Test
    fun backupWithoutNasLeavesThePhoneNasAlone() {
        assertEquals(phone, nasAfterImport(phone, BackupNas()))
    }

    @Test
    fun eachModuleTakesItsOwnNasAndAnOlderFileGivesItsOneNasToAll() {
        val file = BackupFile(
            nas = mapOf(
                "workout" to BackupNas("https://nas.example.com:5001", "alex", baseFolder = "/Training"),
                "vitals" to BackupNas("https://other.example.com", "sam"),
            ),
        )
        assertEquals("/Training", file.nasOf("workout")?.baseFolder)
        assertEquals("sam", file.nasOf("vitals")?.username)
        // A module the file has no NAS for keeps its own.
        assertNull(file.nasOf("mind"))
        val older = BackupFile(nasBaseUrl = "https://nas.example.com:5001", nasUsername = "alex", nasBaseFolder = "/Saude")
        assertEquals("/Saude", older.nasOf("mind")?.baseFolder)
        assertEquals("alex", older.nasOf("workout")?.username)
        assertNull(BackupFile().nasOf("workout"))
    }
}
