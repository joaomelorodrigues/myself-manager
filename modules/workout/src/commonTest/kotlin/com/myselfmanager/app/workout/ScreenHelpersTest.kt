package com.myselfmanager.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScreenHelpersTest {
    @Test
    fun bestLiftsKeepsTheHeaviestDoneSetPerExercise() {
        val old = session("2026-11-02", "Agachamento", LoggedSet(60.0, 5, true), LoggedSet(80.0, 5, false))
        val recent = session("2026-11-09", "Agachamento", LoggedSet(70.0, 5, true))
        val bodyweight = session("2026-11-09", "Prancha", LoggedSet(null, 30, true))
        val lifts = bestLifts(listOf(old, recent, bodyweight))
        assertEquals(listOf("Agachamento" to 70.0), lifts)
    }

    @Test
    fun bestLiftsIsEmptyWithoutHistory() {
        assertTrue(bestLifts(emptyList()).isEmpty())
    }

    private fun session(date: String, name: String, vararg sets: LoggedSet) = WorkoutSession(
        date = date,
        week = 1,
        day = "A",
        finishedAt = "${date}T20:00:00+00:00",
        exercises = listOf(LoggedExercise(id = name, name = name, datasetName = name, sets = sets.toList())),
    )
}
