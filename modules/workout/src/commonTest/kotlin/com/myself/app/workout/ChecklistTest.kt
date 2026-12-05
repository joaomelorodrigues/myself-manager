package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The workout's exercises as a checklist, done in any order, and the values that follow from set to set. */
class ChecklistTest {
    private val session = WorkoutSession(
        date = "2026-11-25",
        week = 1,
        day = "A",
        exercises = listOf(
            LoggedExercise("0025", "Bench press", "barbell bench press", sets = listOf(LoggedSet(60.0, 10), LoggedSet(60.0, 9), LoggedSet(60.0, 8))),
            LoggedExercise("0464", "Plank", "plank", sets = List(2) { LoggedSet() }),
        ),
    )

    @Test
    fun theLastSetTickedCompletesTheExercise() {
        val one = toggleSetIn(session, 0, 0)
        assertFalse(completedBy(session, one, 0, 0))
        assertTrue(exerciseUnderWay(one.exercises[0]))
        val two = toggleSetIn(one, 0, 1)
        val three = toggleSetIn(two, 0, 2)
        assertTrue(completedBy(two, three, 0, 2))
        assertFalse(exerciseUnderWay(three.exercises[0]))
        assertTrue(exerciseDone(three.exercises[0]))
        // Unticking is not completing.
        assertFalse(completedBy(three, toggleSetIn(three, 0, 2), 0, 2))
    }

    @Test
    fun kgAndRepsCarryOnToTheSetsNotDoneYet() {
        val started = toggleSetIn(session, 0, 0)
        val kg = withKgFrom(started, 0, 1, 62.5)
        assertEquals(listOf(60.0, 62.5, 62.5), kg.exercises[0].sets.map { it.kg })
        val reps = withRepsFrom(kg, 0, 1, 10)
        assertEquals(listOf(10, 10, 10), reps.exercises[0].sets.map { it.reps })
        // A set done keeps its own; a change to the last set touches only it.
        val done = toggleSetIn(reps, 0, 2)
        assertEquals(listOf(10, 7, 10), withRepsFrom(done, 0, 1, 7).exercises[0].sets.map { it.reps })
        assertEquals(listOf(60.0, 62.5, 65.0), withKgFrom(reps, 0, 2, 65.0).exercises[0].sets.map { it.kg })
    }

    @Test
    fun anExerciseIsTickedWholeAndUntickedAgain() {
        val started = toggleSetIn(session, 0, 0)
        val ticked = withExerciseChecked(started, 0, timedSeconds = null)
        assertEquals(listOf(LoggedSet(60.0, 10, true), LoggedSet(60.0, 9, true), LoggedSet(60.0, 8, true)), ticked.exercises[0].sets)
        assertEquals(session.exercises[1], ticked.exercises[1])
        // A timed one records its seconds.
        assertEquals(List(2) { LoggedSet(done = true, seconds = 60) }, withExerciseChecked(session, 1, timedSeconds = 60).exercises[1].sets)
        val unticked = withExerciseUnchecked(withExerciseChecked(session, 1, 60), 1)
        assertEquals(List(2) { LoggedSet() }, unticked.exercises[1].sets)
        assertEquals(session.exercises[0].sets, withExerciseUnchecked(ticked, 0).exercises[0].sets)
    }
}
