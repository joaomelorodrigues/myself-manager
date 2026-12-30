package com.myselfmanager.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class FinishOutcomeTest {
    @Test
    fun withoutAServerThereIsNoError() {
        val outcome = finishOutcome(serverReady = false, sent = null, error = "timeout")
        assertEquals("Workout saved", outcome.title)
        assertFalse(outcome.banner.contains("server"))
    }

    @Test
    fun aSentWorkoutSaysSo() {
        assertEquals("Workout saved to the server", finishOutcome(true, 1, null).title)
    }

    @Test
    fun aServerErrorIsShown() {
        val outcome = finishOutcome(true, null, "timeout")
        assertEquals("Workout kept on the phone", outcome.title)
        assertEquals(true, outcome.banner.contains("timeout"))
    }

    @Test
    fun nothingSentWithoutErrorSaysWhenItGoes() {
        assertEquals("Saved on the phone. It goes up with the next sync.", finishOutcome(true, 0, null).banner)
    }
}
