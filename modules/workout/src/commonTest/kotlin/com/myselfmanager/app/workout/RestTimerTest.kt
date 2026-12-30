package com.myselfmanager.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.datetime.LocalDate

class RestTimerTest {
    @Test
    fun restRoundsUpSoTheLastSecondIsShown() {
        assertEquals(90, restSecondsLeft(endsAtMillis = 90_000, nowMillis = 0))
        assertEquals(1, restSecondsLeft(endsAtMillis = 90_000, nowMillis = 89_800))
        assertEquals(0, restSecondsLeft(endsAtMillis = 90_000, nowMillis = 90_000))
    }

    @Test
    fun timeSpentAsleepStillCounts() {
        // Screen off for a minute: the countdown must not resume from where it stalled.
        assertEquals(30, restSecondsLeft(endsAtMillis = 90_000, nowMillis = 60_000))
        assertEquals(0, restSecondsLeft(endsAtMillis = 90_000, nowMillis = 200_000))
    }

    @Test
    fun openSetsCountsEverySetNotTicked() {
        val program = programById("full-body-12")
        val session = blankSession(LocalDate.parse("2026-11-09"), 1, "A", program)
        val total = session.exercises.sumOf { it.sets.size }
        assertEquals(total, openSets(session))
        val ticked = toggleSetIn(session, 0, 0)
        assertEquals(total - 1, openSets(ticked))
    }
}
