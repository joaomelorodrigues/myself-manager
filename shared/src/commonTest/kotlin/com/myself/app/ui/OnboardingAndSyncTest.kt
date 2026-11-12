package com.myself.app.ui

import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.Test
import kotlinx.datetime.LocalTime

class OnboardingAndSyncTest {
    @Test
    fun profileAcceptsBlankAndValidValues() {
        assertNull(profileProblem("", "", ""))
        assertNull(profileProblem("1990-01-31", "178", "74,5"))
    }

    @Test
    fun profileRejectsBadValues() {
        assertEquals("Escolhe a data de nascimento no calendário.", profileProblem("31/01/1990", "", ""))
        assertEquals("A altura vai de 100 a 250 cm.", profileProblem("", "1.78", ""))
        assertEquals("O peso vai de 30 a 300 kg.", profileProblem("", "", "abc"))
    }

    @Test
    fun skippedProfileKeepsWhatIsValidAndDropsTheRest() {
        val skipped = onboardingProfile(" Ana ", "F", "31/01/1990", "178", "abc", " correr ")
        assertEquals("Ana", skipped.name)
        assertEquals("F", skipped.sex)
        assertEquals("", skipped.birthDate)
        assertEquals("178", skipped.heightCm)
        assertEquals("", skipped.weightKg)
        assertEquals("correr", skipped.goal)
        assertTrue(skipped.onboarded)
        val checked = onboardingProfile("", "", "1990-01-31", "1,78", "74,5", "")
        assertEquals("1990-01-31", checked.birthDate)
        assertEquals("", checked.heightCm)
        assertEquals("74.5", checked.weightKg)
    }

    @Test
    fun syncNoteShowsErrorsBeforePendingDays() {
        assertNull(syncNote(UiState(settingsComplete = false, lastError = "x")))
        assertEquals("NAS: Nada novo para enviar.", syncNote(UiState(settingsComplete = true, lastError = "Nothing to upload.", pendingCount = 3)))
        assertEquals("NAS: 3 dias por enviar", syncNote(UiState(settingsComplete = true, pendingCount = 3)))
        assertEquals("NAS em dia", syncNote(UiState(settingsComplete = true, lastSuccess = "2026-11-09T10:00:00Z")))
    }

    @Test
    fun greetingUsesTheFirstNameWhenThereIsOne() {
        assertEquals("Boa tarde, João", greetingFor("  João Rodrigues ", LocalTime(15, 0)))
        assertEquals("Bom dia", greetingFor("", LocalTime(8, 0)))
        assertEquals("Boa noite, Ana", greetingFor("Ana", LocalTime(22, 30)))
    }
}
