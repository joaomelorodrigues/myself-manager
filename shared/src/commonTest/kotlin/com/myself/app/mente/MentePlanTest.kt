package com.myself.app.mente

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MentePlanTest {
    @Test
    fun wednesdayIsAFullSessionWithProspectiveMemory() {
        val wednesday = LocalDate.parse("2026-11-11")
        assertEquals(listOf("respirar", "campo", "rotacao", "schulte", "recordar", "prospetiva"), sessionPlan(wednesday))
        val oddWednesday = LocalDate.parse("2026-11-18")
        assertEquals(listOf("respirar", "campo", "mudanca", "recordar", "prospetiva"), sessionPlan(oddWednesday))
    }

    @Test
    fun fridayIsAFullSession() {
        val friday = LocalDate.parse("2026-11-13")
        assertEquals(listOf("respirar", "campo", "troca", "gono", "recordar"), sessionPlan(friday))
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
        assertEquals("respirar", plan.first())
        assertEquals("campo", plan[1])
        assertEquals(true, plan.contains("nback"))
        assertEquals(true, plan.contains("loci"))
        assertFalse(plan.contains("maos"))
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
        val playing = MentePlace(page = "play", exerciseId = "campo", engaged = true)
        val asked = menteBack(playing)
        assertEquals(true, (asked as MenteBack.Update).place.confirmLeave)
        assertEquals("play", asked.place.page)
        val left = leaveExercise(asked.place)
        assertEquals("hub", left.page)
        assertEquals(null, left.exerciseId)
    }

    @Test
    fun backInASessionReturnsToTheList() {
        val place = MentePlace(page = "play", queue = listOf("respirar", "campo"), step = 1, exerciseId = "campo")
        val next = (menteBack(place) as MenteBack.Update).place
        assertEquals("hub", next.page)
        assertEquals(null, next.exerciseId)
        assertEquals(emptyList<String>(), next.queue)
    }

    @Test
    fun confirmedLeaveInASessionDoesNotReplayTheLastExercise() {
        val place = MentePlace(page = "play", queue = listOf("respirar", "campo", "nback"), step = 2, exerciseId = "nback", engaged = true)
        val asked = (menteBack(place) as MenteBack.Update).place
        assertEquals(true, asked.confirmLeave)
        val left = leaveExercise(asked)
        assertEquals("hub", left.page)
        assertEquals(0, left.step)
    }

    @Test
    fun backFromTheListClosesMente() {
        assertEquals(MenteBack.Close, menteBack(MentePlace(page = "hub")))
    }

    @Test
    fun twoCorrectAnswersRaiseTheLevel() {
        val (level, streak) = stair(2, 1, correct = true, min = 1, max = 5)
        assertEquals(3, level)
        assertEquals(0, streak)
    }
}