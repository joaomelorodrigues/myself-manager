package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals

/** Workout's sessions as records on the Myself Server, and its files on the NAS taken there. */
class WorkoutEntriesTest {
    private val finished = WorkoutSession(
        date = "2026-11-16",
        week = 2,
        day = "A",
        finishedAt = "2026-11-16T08:45:00+00:00",
        planId = "mine",
        planName = "My plan",
    )

    @Test
    fun aSessionFileOnTheNasByEitherNameIsItsEntry() {
        val text = finished.encode()
        assertEquals(listOf("2026-11-16_A"), nasSession("workout_2026-11-16_A.json", text).map { it.id })
        assertEquals(listOf("2026-11-16_A"), nasSession("treino_2026-11-16_A.json", text).map { it.id })
        assertEquals(emptyList(), nasSession("notes.json", text))
        assertEquals(emptyList(), nasSession("workout_2026-11-17_B.json", finished.copy(finishedAt = null).encode()))
    }
}
