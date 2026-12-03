package com.myself.app.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** What an imported backup does to the NAS account on the phone. */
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
    fun sameNasAccountKeepsPasswordAndTrustedPhone() {
        val file = BackupFile(nasBaseUrl = "https://nas.example.com:5001/", nasUsername = "Alex", nasBaseFolder = "/Saude")
        val after = nasAfterImport(phone, file)
        assertEquals("secret", after.password)
        assertEquals("device-1", after.deviceId)
        assertEquals("/Saude", after.baseFolder)
    }

    @Test
    fun otherNasAccountDropsPasswordAndTrustedPhone() {
        val file = BackupFile(nasBaseUrl = "https://other.example.com:5001", nasUsername = "sam")
        val after = nasAfterImport(phone, file)
        assertEquals("", after.password)
        assertNull(after.deviceId)
        assertEquals("sam", after.username)
        assertFalse(after.isComplete)
    }

    @Test
    fun backupWithoutNasLeavesThePhoneNasAlone() {
        val after = nasAfterImport(phone, BackupFile())
        assertEquals(phone, after)
    }
}
