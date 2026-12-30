package com.myselfmanager.app.workout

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

    @Test
    fun undoTakesBackTheLastSetDoneOneAtATime() {
        val two = toggleSetIn(toggleSetIn(session, 0, 0), 0, 1)
        assertEquals(1, lastSetDone(two, 0))
        assertEquals("Set 3 of 3", setLabel(two.exercises[0]))
        val one = withLastSetUndone(two, 0)
        assertEquals(listOf(true, false, false), one.exercises[0].sets.map { it.done })
        assertEquals("Set 2 of 3", setLabel(one.exercises[0]))
        val none = withLastSetUndone(one, 0)
        assertEquals(null, lastSetDone(none, 0))
        // Nothing left to take back; the plank is left alone.
        assertEquals(none, withLastSetUndone(none, 0))
        assertEquals(session.exercises[1], none.exercises[1])
        // A timed set forgets its seconds.
        val plank = withLastSetUndone(withExerciseChecked(session, 1, 30), 1)
        assertEquals(listOf(LoggedSet(done = true, seconds = 30), LoggedSet()), plank.exercises[1].sets)
    }

    @Test
    fun anExerciseLeftOutNoLongerCountsAndComesBack() {
        val started = toggleSetIn(session, 0, 0)
        assertEquals(4, openSets(started))
        val out = withExerciseLeftOut(started, 0)
        assertTrue(out.exercises[0].leftOut)
        assertTrue(exerciseOver(out.exercises[0]))
        assertFalse(exerciseUnderWay(out.exercises[0]))
        // Its set done stays; the two left no longer count.
        assertEquals(listOf(true, false, false), out.exercises[0].sets.map { it.done })
        assertEquals(2, openSets(out))
        assertEquals(started, withExerciseLeftOut(out, 0, leftOut = false))
        // Ticked from the list, it comes back done.
        val ticked = withExerciseChecked(out, 0, null)
        assertFalse(ticked.exercises[0].leftOut)
        assertTrue(exerciseDone(ticked.exercises[0]))
    }

    @Test
    fun leftOutIsWrittenOnlyWhenTrue() {
        assertFalse(session.encode().contains("leftOut"))
        val out = withExerciseLeftOut(session, 1)
        assertTrue(out.encode().contains("\"leftOut\": true"))
        assertEquals(listOf(false, true), decodeWorkoutSession(out.encode()).exercises.map { it.leftOut })
    }
}
