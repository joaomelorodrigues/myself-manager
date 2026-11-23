package com.myself.app.treino

import com.myself.app.notify.nextTrainingAlarm
import com.myself.app.notify.nextTrainingReminder
import com.myself.app.nutri.gymDayCodes
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusWeeks
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * No weekday is a training day: you pick the workout, the app suggests the one after the last you
 * did. The week strip, nutrition's gym days and the reminders follow what was done, not a schedule.
 */
class FreeChoiceTest {
    private val start = LocalDate.parse("2026-11-09") // a Monday
    private val plan = CustomPlan(
        id = "meu-livre01",
        name = "Livre",
        weeks = 4,
        days = listOf(
            CustomDay("UA", "Treino A", listOf(CustomItem("0001", "Agachamento"))),
            CustomDay("UB", "Treino B", listOf(CustomItem("0002", "Remada"))),
            CustomDay("UC", "Cardio", listOf(CustomItem("0003", "Bicicleta", reps = "20 min")), easy = true),
        ),
    )
    private val program = plan.toProgram()

    @AfterTest
    fun tearDown() {
        CustomPlanRegistry.clear()
        restoreFileSystem()
    }

    private fun done(date: String, day: String, planId: String = plan.id, at: String = "${date}T19:00:00+00:00") =
        TreinoSession(date = date, week = 1, day = day, planId = planId, finishedAt = at)

    @Test
    fun theSuggestionFollowsThePlansOrder() {
        assertEquals("UA", suggestedDay(program, emptyList()))
        assertEquals("UB", suggestedDay(program, listOf(done("2026-11-09", "UA"))))
        // After the last workout it starts over.
        assertEquals("UA", suggestedDay(program, listOf(done("2026-11-09", "UA"), done("2026-11-10", "UC"))))
        // The latest counts, also on the same day.
        assertEquals(
            "UC",
            suggestedDay(program, listOf(done("2026-11-11", "UB", at = "2026-11-11T18:00:00+00:00"), done("2026-11-11", "UA", at = "2026-11-11T08:00:00+00:00"))),
        )
        // Workouts of another plan, and one not finished, change nothing.
        val other = done("2026-11-12", "UB", planId = "meu-outro")
        val open = TreinoSession(date = "2026-11-12", week = 1, day = "UA", planId = plan.id)
        assertEquals("UB", suggestedDay(program, listOf(done("2026-11-09", "UA"), other, open)))
    }

    @Test
    fun aPlanIsItsWorkoutsInOrder() {
        assertEquals(listOf("UA", "UB", "UC"), program.days.map { it.id })
        assertEquals("3 treinos", program.rhythm())
        assertEquals("3 treinos · 3 exercícios.", program.summary)
        assertEquals("", program.days.first().weekdayName)
    }

    @Test
    fun theWeekStripShowsWhatWasDoneAndToday() {
        val wednesday = start.plusDays(2)
        val strip = weekStrip(wednesday, listOf(done("2026-11-09", "UA")), hasPlan = true)
        assertEquals(
            listOf("feito", "sem treino", "hoje", "sem treino", "sem treino", "sem treino", "sem treino"),
            strip.map { it.state },
        )
        // A workout of another plan counts too; without a plan today is not marked.
        val other = done("2026-11-10", "GA", planId = GYM_PLAN_ID)
        assertEquals(
            listOf("sem treino", "feito", "sem treino", "sem treino", "sem treino", "sem treino", "sem treino"),
            weekStrip(wednesday, listOf(other), hasPlan = false).map { it.state },
        )
    }

    @Test
    fun gymDaysAreTheDaysTrainedThisWeek() {
        val wednesday = start.plusDays(2)
        val sessions = listOf(
            done("2026-11-09", "GA", planId = GYM_PLAN_ID),
            // Zone 2 cardio is not a gym day.
            done("2026-11-14", "GZ", planId = GYM_PLAN_ID),
            // A walk in place of the workout is not either.
            done("2026-11-11", "GB", planId = GYM_PLAN_ID).copy(walkInstead = true),
            // Last week.
            done("2026-11-06", "GC", planId = GYM_PLAN_ID),
            done("2026-11-13", "GC", planId = GYM_PLAN_ID),
            // Not finished.
            TreinoSession(date = "2026-11-10", week = 1, day = "GB", planId = GYM_PLAN_ID),
        )
        assertEquals(setOf("Seg", "Sex"), gymDayCodes(sessions, wednesday))
    }

    @Test
    fun theReminderComesEachDayUntilYouTrain() {
        val wednesday = LocalDateTime(2026, 11, 11, 9, 0)
        assertEquals(LocalDateTime(2026, 11, 11, 18, 0), nextTrainingAlarm(program, start, wednesday, 18, 0))
        // Trained today: tomorrow.
        val trained = setOf(LocalDate(2026, 11, 11))
        assertEquals(LocalDateTime(2026, 11, 12, 18, 0), nextTrainingAlarm(program, start, wednesday, 18, 0, trained))
        // Past the hour: tomorrow.
        assertEquals(LocalDateTime(2026, 11, 12, 18, 0), nextTrainingAlarm(program, start, LocalDateTime(2026, 11, 11, 19, 0), 18, 0))
        // Before the plan starts: its first day.
        assertEquals(LocalDateTime(2026, 11, 9, 18, 0), nextTrainingAlarm(program, start, LocalDateTime(2026, 11, 2, 9, 0), 18, 0))
        // Four weeks, then the plan is over.
        val last = start.plusWeeks(4).plusDays(-1)
        assertEquals(LocalDateTime(last.year, last.month, last.day, 18, 0), nextTrainingAlarm(program, start, LocalDateTime(last.year, last.month, last.day, 9, 0), 18, 0))
        assertNull(nextTrainingAlarm(program, start, LocalDateTime(last.year, last.month, last.day, 19, 0), 18, 0))
    }

    @Test
    fun theReminderNamesTheSuggestedWorkout() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(plan)
        val active = ActivePlan(plan.id, start.toString())
        val now = LocalDateTime(2026, 11, 11, 9, 0)
        assertEquals("Treino A", nextTrainingReminder(active, now, 18, 0)?.session)
        assertEquals("Treino B", nextTrainingReminder(active, now, 18, 0, finished = listOf(done("2026-11-10", "UA")))?.session)
    }
}
