package com.myselfmanager.wear.workout

import com.myselfmanager.app.wearlink.WearDay
import com.myselfmanager.app.wearlink.WearExercise
import com.myselfmanager.app.wearlink.WearPlan
import com.myselfmanager.app.wearlink.WearSet
import com.myselfmanager.wear.core.WatchStatus
import org.junit.Assert.assertEquals
import org.junit.Test

/** Workout's line on the watch's main list. */
class WorkoutStatusTest {
    private val bench = WearExercise(id = "0025", name = "Bench press", reps = "8–10", sets = listOf(WearSet(60.0, 10), WearSet(60.0, 10)))
    private val dayA = WearDay("UA", "Workout A", exercises = listOf(bench))
    private val dayB = WearDay("UB", "Workout B", exercises = listOf(bench))
    private val plan = WearPlan(
        generatedAt = "2026-11-25T08:00:00+00:00", date = "2026-11-25", planId = "my-1", planName = "Gym",
        suggestedDay = "UB", days = listOf(dayA, dayB),
    )
    private val today = "2026-11-25"

    @Test
    fun aWorkoutUnderWayInOrange() {
        val workout = startWorkout(plan, dayA, today, "2026-11-25T18:00:00+00:00").completeSet(1_000L)
        assertEquals(WatchStatus("Workout A · 1 of 2 sets", now = true), workoutStatus(plan, workout, emptyList(), today))
    }

    @Test
    fun theNextOneThenWhatIsDoneToday() {
        assertEquals(WatchStatus("Next: Workout B"), workoutStatus(plan, null, emptyList(), today))
        assertEquals(WatchStatus("Workout B done today"), workoutStatus(plan.copy(doneToday = listOf("UB")), null, emptyList(), today))
        // The phone's copy is from yesterday: what it says was done is not today's.
        assertEquals(WatchStatus("Next: Workout B"), workoutStatus(plan.copy(date = "2026-11-24", doneToday = listOf("UB")), null, emptyList(), today))
    }

    @Test
    fun noPlanYet() {
        assertEquals(WatchStatus("No plan from the phone yet"), workoutStatus(null, null, emptyList(), today))
        assertEquals(WatchStatus("No plan yet"), workoutStatus(WearPlan(date = today), null, emptyList(), today))
    }
}
