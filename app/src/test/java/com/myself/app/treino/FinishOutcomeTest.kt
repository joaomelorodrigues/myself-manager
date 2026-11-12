package com.myself.app.treino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FinishOutcomeTest {
    @Test
    fun withoutANasThereIsNoError() {
        val outcome = finishOutcome(nasReady = false, sent = null, error = "timeout")
        assertEquals("Treino guardado", outcome.title)
        assertFalse(outcome.banner.contains("NAS"))
    }

    @Test
    fun aSentFileSaysSo() {
        assertEquals("Treino guardado no NAS", finishOutcome(true, 1, null).title)
    }

    @Test
    fun aNasErrorIsShown() {
        val outcome = finishOutcome(true, null, "timeout")
        assertEquals("Treino ficou no telemóvel", outcome.title)
        assertEquals(true, outcome.banner.contains("timeout"))
    }

    @Test
    fun nothingSentWithoutErrorStillExplains() {
        assertEquals("Guardado no telemóvel. O NAS não aceitou o envio.", finishOutcome(true, 0, null).banner)
    }
}
