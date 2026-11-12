package com.myself.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BackupParseTest {
    private fun rejected(text: String): String {
        try {
            parseBackup(text)
        } catch (e: BackupRejected) {
            return e.message.orEmpty()
        }
        fail("expected the file to be refused")
        return ""
    }

    @Test
    fun notJsonIsRefused() {
        assertTrue(rejected("olá").contains("não é uma cópia"))
        assertTrue(rejected("[1,2]").contains("não é uma cópia"))
    }

    @Test
    fun missingVersionIsRefused() {
        assertTrue(rejected("""{"treinos": []}""").contains("não é uma cópia"))
    }

    @Test
    fun newerVersionAsksForAnUpdate() {
        assertTrue(rejected("""{"version": 99, "treinos": []}""").contains("Atualiza"))
    }

    @Test
    fun emptyObjectIsRefused() {
        assertTrue(rejected("""{"version": 2}""").contains("vazia"))
    }

    @Test
    fun brokenFieldIsRefused() {
        assertTrue(rejected("""{"version": 2, "treinos": "x"}""").contains("danificada"))
    }

    @Test
    fun versionOneKeepsPlanAndNutritionUntouched() {
        val file = parseBackup("""{"version": 1, "profile": {"name": "Alex"}, "treinos": []}""")
        assertEquals("Alex", file.profile.name)
        assertNull(file.activePlan)
        assertNull(file.nutri)
    }

    @Test
    fun summaryCountsWhatCameIn() {
        val file = parseBackup("""{"version": 2, "treinos": [], "rede": []}""")
        val line = importSummary(file)
        assertTrue(line.startsWith("Cópia importada: 0 treinos"))
        assertTrue(line.contains("palavra-passe"))
    }
}
