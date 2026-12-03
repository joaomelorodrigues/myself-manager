package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class FinishOutcomeTest {
    @Test
    fun withoutANasThereIsNoError() {
        val outcome = finishOutcome(nasReady = false, sent = null, error = "timeout")
        assertEquals("Workout saved", outcome.title)
        assertFalse(outcome.banner.contains("NAS"))
    }

    @Test
    fun aSentFileSaysSo() {
        assertEquals("Workout saved to the NAS", finishOutcome(true, 1, null).title)
    }

    @Test
    fun aNasErrorIsShown() {
        val outcome = finishOutcome(true, null, "timeout")
        assertEquals("Workout kept on the phone", outcome.title)
        assertEquals(true, outcome.banner.contains("timeout"))
    }

    @Test
    fun nothingSentWithoutErrorStillExplains() {
        assertEquals("Saved on the phone. The NAS didn't accept the upload.", finishOutcome(true, 0, null).banner)
    }
}
