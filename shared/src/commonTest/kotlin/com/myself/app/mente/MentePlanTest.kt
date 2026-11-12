package com.myself.app.mente

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class MentePlanTest {
    @Test
    fun tennisDayIsOnlyBreathAndRecall() {
        val wednesday = LocalDate.parse("2026-11-11")
        val plan = sessionPlan(wednesday, setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(listOf("respirar", "recordar"), plan)
    }

    @Test
    fun mondayIncludesSpeedAndNBack() {
        val monday = LocalDate.parse("2026-11-09")
        val plan = sessionPlan(monday, setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals("respirar", plan.first())
        assertEquals("campo", plan[1])
        assertEquals(true, plan.contains("nback"))
        assertEquals(true, plan.contains("loci"))
        assertFalse(plan.contains("maos"))
    }

    @Test
    fun oddWeekUsesTheExtraCore() {
        val monday = LocalDate.parse("2026-11-16")
        val plan = sessionPlan(monday, setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
        assertEquals(true, plan.contains("span"))
        assertEquals(false, plan.contains("nback"))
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