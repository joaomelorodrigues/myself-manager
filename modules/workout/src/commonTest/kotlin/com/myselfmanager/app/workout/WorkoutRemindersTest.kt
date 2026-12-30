package com.myselfmanager.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/** Times are Lisbon wall-clock times, as the scheduler passes them. */
class WorkoutRemindersTest {
    @Test
    fun trainingAlarmComesEveryDayUntilTrained() {
        // No weekday is a rest day: you pick when to train.
        val plan = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val tuesdayMorning = LocalDateTime(2026, 11, 10, 9, 0)
        val next = nextTrainingAlarm(plan, start, tuesdayMorning, 18, 0)!!
        assertEquals(10, next.day)
        assertEquals(18, next.hour)
    }

    @Test
    fun trainingAlarmSkipsADayAlreadyTrained() {
        val plan = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val mondayMorning = LocalDateTime(2026, 11, 9, 9, 0)
        assertEquals(9, nextTrainingAlarm(plan, start, mondayMorning, 18, 0)!!.day)
        val trained = setOf(LocalDate.parse("2026-11-09"))
        assertEquals(10, nextTrainingAlarm(plan, start, mondayMorning, 18, 0, trained = trained)!!.day)
    }

    @Test
    fun finishedPlanSchedulesNoTrainingAlarm() {
        val plan = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val longAfter = LocalDateTime(2027, 6, 1, 9, 0)
        assertNull(nextTrainingAlarm(plan, start, longAfter, 18, 0))
    }

    @Test
    fun workoutCopyNamesTheSession() {
        val (title, body) = workoutCopy("Full body 12 weeks", "Workout A", afternoon = true)
        assertEquals("Workout soon", title)
        assertEquals("Full body 12 weeks · Workout A", body)
    }
}
