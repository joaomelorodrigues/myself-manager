package com.myselfmanager.app.mind

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MindPlanTest {
    @Test
    fun wednesdayIsAFullSessionWithProspectiveMemory() {
        val wednesday = LocalDate.parse("2026-11-11")
        assertEquals(listOf("breathe", "visual-field", "rotation", "schulte", "recall", "prospective"), sessionPlan(wednesday))
        val oddWednesday = LocalDate.parse("2026-11-18")
        assertEquals(listOf("breathe", "visual-field", "change-detection", "recall", "prospective"), sessionPlan(oddWednesday))
    }

    @Test
    fun fridayIsAFullSession() {
        val friday = LocalDate.parse("2026-11-13")
        assertEquals(listOf("breathe", "visual-field", "task-switch", "gono", "recall"), sessionPlan(friday))
    }

    @Test
    fun theSessionIsDoneOnceAllItSavesIsLoggedThatDay() {
        val monday = LocalDate.parse("2026-11-09")
        fun logged(vararg ids: String, day: String = "2026-11-09") = ids.map { MindAttempt(it, "${day}T10:00:00Z", 1.0, "", 1) }
        val core = logged("breathe", "visual-field", "nback")
        // No cards due and no palace: neither logs anything when passed over.
        assertEquals(true, sessionDone(MindFile(attempts = core), monday))
        assertFalse(sessionDone(MindFile(attempts = core.dropLast(1)), monday))
        assertFalse(sessionDone(MindFile(attempts = logged("breathe", "visual-field", "nback", day = "2026-11-08")), monday))
        // With a card due and a palace, both count.
        val full = MindFile(attempts = core, places = listOf("a", "b", "c"), cards = listOf(RecallCard("1", "Capital", "Lisbon", 0, "2026-11-09")))
        assertFalse(sessionDone(full, monday))
        assertFalse(sessionDone(full.copy(attempts = core + logged("recall")), monday))
        assertEquals(true, sessionDone(full.copy(attempts = core + logged("recall", "loci")), monday))
    }

    @Test
    fun breathIsLongerAtTheWeekend() {
        assertEquals(3, breathMinutes(LocalDate.parse("2026-11-11")))
        assertEquals(3, breathMinutes(LocalDate.parse("2026-11-13")))
        assertEquals(10, breathMinutes(LocalDate.parse("2026-11-14")))
        assertEquals(10, breathMinutes(LocalDate.parse("2026-11-15")))
    }

    @Test
    fun mondayIncludesSpeedAndNBack() {
        val monday = LocalDate.parse("2026-11-09")
        val plan = sessionPlan(monday)
        assertEquals("breathe", plan.first())
        assertEquals("visual-field", plan[1])
        assertEquals(true, plan.contains("nback"))
        assertEquals(true, plan.contains("loci"))
        assertFalse(plan.contains("hands"))
    }

    @Test
    fun oddWeekUsesTheExtraCore() {
        val monday = LocalDate.parse("2026-11-16")
        val plan = sessionPlan(monday)
        assertEquals(true, plan.contains("span"))
        assertEquals(false, plan.contains("nback"))
    }

    @Test
    fun isoWeeksMatchAcrossYearEdges() {
        // Same numbers as java.time WeekFields.ISO.weekOfWeekBasedYear().
        assertEquals(46, isoWeekOfYear(LocalDate.parse("2026-11-09")))
        assertEquals(47, isoWeekOfYear(LocalDate.parse("2026-11-16")))
        assertEquals(53, isoWeekOfYear(LocalDate.parse("2026-12-31")))
        assertEquals(53, isoWeekOfYear(LocalDate.parse("2027-01-03")))
        assertEquals(1, isoWeekOfYear(LocalDate.parse("2027-01-04")))
        assertEquals(1, isoWeekOfYear(LocalDate.parse("2024-12-30")))
        assertEquals(52, isoWeekOfYear(LocalDate.parse("2023-01-01")))
    }

    @Test
    fun backFromARunningExerciseAsksAndDoesNotSave() {
        val playing = MindPlace(page = "play", exerciseId = "visual-field", engaged = true)
        val asked = mindBack(playing)
        assertEquals(true, (asked as MindBack.Update).place.confirmLeave)
        assertEquals("play", asked.place.page)
        val left = leaveExercise(asked.place)
        assertEquals("hub", left.page)
        assertEquals(null, left.exerciseId)
    }

    @Test
    fun backInASessionReturnsToTheList() {
        val place = MindPlace(page = "play", queue = listOf("breathe", "visual-field"), step = 1, exerciseId = "visual-field")
        val next = (mindBack(place) as MindBack.Update).place
        assertEquals("hub", next.page)
        assertEquals(null, next.exerciseId)
        assertEquals(emptyList<String>(), next.queue)
    }

    @Test
    fun confirmedLeaveInASessionDoesNotReplayTheLastExercise() {
        val place = MindPlace(page = "play", queue = listOf("breathe", "visual-field", "nback"), step = 2, exerciseId = "nback", engaged = true)
        val asked = (mindBack(place) as MindBack.Update).place
        assertEquals(true, asked.confirmLeave)
        val left = leaveExercise(asked)
        assertEquals("hub", left.page)
        assertEquals(0, left.step)
    }

    @Test
    fun backFromTheListClosesMind() {
        assertEquals(MindBack.Close, mindBack(MindPlace(page = "hub")))
    }

    @Test
    fun twoCorrectAnswersRaiseTheLevel() {
        val (level, streak) = stair(2, 1, correct = true, min = 1, max = 5)
        assertEquals(3, level)
        assertEquals(0, streak)
    }
}