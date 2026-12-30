package com.myselfmanager.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals

class TimedSetTest {
    @Test
    fun countdownSwitchesSidesHalfway() {
        val oneSide = WorkTimer(exercise = 0, set = 1, left = 25, total = 30)
        assertEquals(1, oneSide.side)
        assertEquals(25, oneSide.sideLeft)

        val start = WorkTimer(exercise = 2, set = 0, left = 60, total = 60, sides = 2)
        assertEquals(1, start.side)
        assertEquals(30, start.sideLeft)
        assertEquals(0f, start.progress)
        val firstSide = start.copy(left = 31)
        assertEquals(1, firstSide.side)
        assertEquals(1, firstSide.sideLeft)
        val secondSide = start.copy(left = 30)
        assertEquals(2, secondSide.side)
        assertEquals(30, secondSide.sideLeft)
        assertEquals(0.5f, secondSide.progress)
        assertEquals(1f, start.copy(left = 0).progress)
    }

    @Test
    fun homeSummaryCountsRepsTimeAndRepRecords() {
        val earlier = listOf(
            WorkoutSession(
                date = "2026-11-09", week = 1, day = "FSA", finishedAt = "x", planId = "home-strength",
                exercises = listOf(LoggedExercise("0662", "Push-up", "push-up", sets = listOf(LoggedSet(reps = 10, done = true)))),
            ),
        )
        val today = WorkoutSession(
            date = "2026-11-16", week = 2, day = "FSA", finishedAt = "y", planId = "home-strength",
            exercises = listOf(
                LoggedExercise("0662", "Push-up", "push-up", sets = listOf(LoggedSet(reps = 12, done = true), LoggedSet(reps = 9, done = true), LoggedSet(reps = 20, done = false))),
                LoggedExercise("3165", "Towel row", "row", sets = listOf(LoggedSet(reps = 10, done = true))),
                LoggedExercise("0624", "Wall sit with march", "march sit", sets = listOf(LoggedSet(done = true, seconds = 30), LoggedSet(done = true, seconds = 30))),
            ),
        )
        val recap = homeRecap(today, earlier)
        assertEquals(31, recap.reps)
        assertEquals(60, recap.seconds)
        // The towel row is done for the first time: no record to beat yet.
        assertEquals(listOf("Push-up · 12 reps"), recap.records)
        assertEquals(emptyList(), homeRecap(today, earlier + today).records.filter { it.startsWith("Push-up") })

        val weeks = weeklySets(earlier + today)
        assertEquals(1.0, weeks[0].second)
        assertEquals(5.0, weeks[1].second)
        assertEquals(listOf("Push-up" to 12, "Towel row" to 10), bestReps(earlier + today))
    }

    @Test
    fun theKitLineSaysOnlyWhatThereIs() {
        assertEquals("Barbell · effort 6–7 of 10", kitLine("Barbell", "6–7"))
        assertEquals("Effort 8 of 10", kitLine("", "8"))
        assertEquals("Body weight", kitLine("Body weight", ""))
        assertEquals("", kitLine("", ""))
    }

    @Test
    fun compactLabelsForRows() {
        assertEquals("8–12/leg", compactReps("8–12 per leg"))
        assertEquals("30 s/side", compactReps("30 s per side"))
        assertEquals("8/side", compactReps("8/side"))
    }
}
