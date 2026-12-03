package com.myself.app.nutri

import com.myself.app.platform.plusDays
import com.myself.app.workout.GYM_PLAN_ID
import com.myself.app.workout.WorkoutSession
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The gym days, which pick the training days' meals, are the days a workout was done this week. */
class GymDaysTest {
    private val start = LocalDate.parse("2026-11-09") // a Monday

    private fun done(date: String, day: String, planId: String = GYM_PLAN_ID, at: String = "${date}T19:00:00+00:00") =
        WorkoutSession(date = date, week = 1, day = day, planId = planId, finishedAt = at)

    @Test
    fun gymDaysAreTheDaysTrainedThisWeek() {
        val wednesday = start.plusDays(2)
        val sessions = listOf(
            done("2026-11-09", "GA"),
            // Zone 2 cardio is not a gym day.
            done("2026-11-14", "GZ"),
            // A walk in place of the workout is not either.
            done("2026-11-11", "GB").copy(walkInstead = true),
            // Last week.
            done("2026-11-06", "GC"),
            done("2026-11-13", "GC"),
            // Not finished.
            WorkoutSession(date = "2026-11-10", week = 1, day = "GB", planId = GYM_PLAN_ID),
        )
        assertEquals(setOf("Seg", "Sex"), gymDayCodes(sessions, wednesday))
    }

    @Test
    fun noWorkoutMeansNoGymDays() {
        // A fresh install, with no plan and nothing trained.
        assertTrue(gymDayCodes(emptyList(), start).isEmpty())
    }
}
