package com.myself.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingAndSyncTest {
    @Test
    fun profileAcceptsBlankAndValidValues() {
        assertNull(profileProblem("", "", ""))
        assertNull(profileProblem("1990-01-31", "178", "74,5"))
    }

    @Test
    fun profileRejectsBadValues() {
        assertEquals("Escreve a data como 1990-01-31.", profileProblem("31/01/1990", "", ""))
        assertEquals("A altura vai de 100 a 250 cm.", profileProblem("", "1.78", ""))
        assertEquals("O peso vai de 30 a 300 kg.", profileProblem("", "", "abc"))
    }

    @Test
    fun syncNoteShowsErrorsBeforePendingDays() {
        assertNull(syncNote(UiState(settingsComplete = false, lastError = "x")))
        assertEquals("NAS: Nada novo para enviar.", syncNote(UiState(settingsComplete = true, lastError = "Nothing to upload.", pendingCount = 3)))
        assertEquals("NAS: 3 dias por enviar", syncNote(UiState(settingsComplete = true, pendingCount = 3)))
        assertEquals("NAS em dia", syncNote(UiState(settingsComplete = true, lastSuccess = "2026-11-09T10:00:00Z")))
    }
}
