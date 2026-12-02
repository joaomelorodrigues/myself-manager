package com.myself.app.notify

import com.myself.app.nutri.MealSlot
import com.myself.app.nutri.WindowDay
import com.myself.app.nutri.nextFastSummary
import com.myself.app.nutri.nextMealNotice
import com.myself.app.nutri.nextSupperAt
import com.myself.app.nutri.nextWindowAlert
import com.myself.app.workout.nextTrainingAlarm
import com.myself.app.workout.workoutCopy
import com.myself.app.workout.GYM_PLAN_ID
import com.myself.app.workout.programById
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Times are Lisbon wall-clock times, as the scheduler passes them. */
class ReminderPlanTest {
    @Test
    fun supperReminderIsAtTen() {
        val mondayEvening = LocalDateTime(2026, 11, 9, 21, 0)
        assertEquals(LocalDateTime(2026, 11, 9, 22, 0), nextSupperAt(mondayEvening) { true })
        // Past 22:00 it is tomorrow's.
        val late = LocalDateTime(2026, 11, 9, 22, 15)
        assertEquals(LocalDateTime(2026, 11, 10, 22, 0), nextSupperAt(late) { true })
    }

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
    fun mindReminderMovesToTomorrowWhenDoneToday() {
        val morning = LocalDateTime(2026, 11, 10, 7, 0)
        assertEquals(10, nextDailyAlarm(morning, 8, 0).day)
        assertEquals(11, nextDailyAlarm(morning, 8, 0, doneToday = true).day)
    }

    @Test
    fun bedtimeIsLaterTodayOrTomorrow() {
        val morning = LocalDateTime(2026, 11, 10, 9, 0)
        val tonight = nextDailyAlarm(morning, 23, 0)
        assertEquals(10, tonight.day)
        assertEquals(23, tonight.hour)
        val after = LocalDateTime(2026, 11, 10, 23, 30)
        assertEquals(11, nextDailyAlarm(after, 23, 0).day)
    }

    @Test
    fun mealNoticeLeadsAndSkipsAClusterAlreadyDue() {
        val now = LocalDateTime(2026, 11, 9, 10, 0)
        val slots = listOf(
            MealSlot(LocalDateTime(2026, 11, 9, 13, 0), "Lunch"),
            MealSlot(LocalDateTime(2026, 11, 9, 13, 8), "Snack"),
            MealSlot(LocalDateTime(2026, 11, 9, 16, 30), "Dinner"),
        )
        val notice = nextMealNotice(slots, now, 15)
        assertEquals("Next meals", notice?.title)
        assertEquals("Lunch at 13:00 · Snack at 13:08", notice?.body)
        assertEquals(12, notice?.at?.hour)
        assertEquals(45, notice?.at?.minute)
        val later = LocalDateTime(2026, 11, 9, 12, 50)
        val next = nextMealNotice(slots, later, 15)
        assertEquals("Dinner at 16:30", next?.title)
    }

    @Test
    fun fastingSummaryOnlyWhenTomorrowWasChosen() {
        val now = LocalDateTime(2026, 11, 9, 18, 0)
        assertNull(nextFastSummary(now, emptyList()))
        val tomorrow = WindowDay(LocalDate(2026, 11, 10), "16:8", LocalTime(12, 0), LocalTime(20, 0))
        val note = nextFastSummary(now, listOf(tomorrow))
        assertEquals(9, note?.at?.day)
        assertEquals(21, note?.at?.hour)
        assertEquals(30, note?.at?.minute)
        assertEquals("16:8 · 12:00–20:00", note?.body)
        val open = nextWindowAlert(now, listOf(tomorrow), closing = false)
        assertEquals("16:8 window opens at 12:00", open?.title)
        assertEquals(10, open?.at?.day)
        assertEquals(11, open?.at?.hour)
        assertEquals(55, open?.at?.minute)
    }

    @Test
    fun workoutCopyNamesTheSession() {
        val (title, body) = workoutCopy("Full body 12 weeks", "Workout A", afternoon = true)
        assertEquals("Workout soon", title)
        assertEquals("Full body 12 weeks · Workout A", body)
    }
}
