package com.myself.app.settings

import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.test.Test

class BackupParseTest {
    private fun rejected(text: String): String {
        try {
            parseBackup(text)
        } catch (e: BackupRejected) {
            return e.message.orEmpty()
        }
        fail("expected the file to be refused")
    }

    @Test
    fun notJsonIsRefused() {
        assertTrue(rejected("olá").contains("não é uma cópia"))
        assertTrue(rejected("[1,2]").contains("não é uma cópia"))
    }

    @Test
    fun missingVersionIsRefused() {
        assertTrue(rejected("""{"workouts": []}""").contains("não é uma cópia"))
    }

    @Test
    fun newerVersionAsksForAnUpdate() {
        assertTrue(rejected("""{"version": 99, "workouts": []}""").contains("Atualiza"))
    }

    @Test
    fun emptyObjectIsRefused() {
        assertTrue(rejected("""{"version": 2}""").contains("vazia"))
    }

    @Test
    fun brokenFieldIsRefused() {
        assertTrue(rejected("""{"version": 2, "workouts": "x"}""").contains("danificada"))
    }

    @Test
    fun versionOneKeepsPlanAndNutritionUntouched() {
        val file = parseBackup("""{"version": 1, "profile": {"name": "Alex"}, "workouts": []}""")
        assertEquals("Alex", file.profile.name)
        assertNull(file.activePlan)
        assertNull(file.nutri)
    }

    @Test
    fun oldBackupWithTennisDaysStillImports() {
        val file = parseBackup("""{"version": 2, "profile": {"name": "Alex"}, "tennisDays": [3, 5], "workouts": [], "network": []}""")
        assertEquals("Alex", file.profile.name)
        assertEquals(0, file.workouts.size)
    }

    @Test
    fun summaryCountsWhatCameIn() {
        val file = parseBackup("""{"version": 2, "workouts": [], "network": []}""")
        val line = importSummary(file, needsPassword = true)
        assertTrue(line.startsWith("Cópia importada: 0 treinos"))
        assertTrue(line.contains("palavra-passe"))
    }

    @Test
    fun summaryOnlyAsksForThePasswordWhenItIsMissing() {
        val file = parseBackup("""{"version": 2, "workouts": []}""")
        assertFalse(importSummary(file, needsPassword = false).contains("palavra-passe"))
    }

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
