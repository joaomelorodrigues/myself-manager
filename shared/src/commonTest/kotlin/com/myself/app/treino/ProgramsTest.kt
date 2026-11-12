package com.myself.app.treino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ProgramsTest {
    private val start = LocalDate.parse("2026-11-09")

    @Test
    fun libraryHasTheRecommendedFullBodyPlanAndThreeOthers() {
        assertTrue(PROGRAMS.size >= 4)
        assertEquals("corpo-12", PROGRAMS.first { it.recommended }.id)
        assertEquals("3 dias + cardio", programById("corpo-12").rhythm())
        val corpo = programById("corpo-12")
        assertEquals(LocalDate.parse("2026-11-11"), nextWorkout(corpo, start, LocalDate.parse("2026-11-09")).date)
        assertEquals("B", nextWorkout(corpo, start, LocalDate.parse("2026-11-09")).dayId)
        assertEquals(LocalDate.parse("2026-11-11"), nextWorkout(corpo, start, LocalDate.parse("2026-11-10")).date)
        assertEquals("4 dias", programById("upper-lower").rhythm())
        assertTrue(PROGRAMS.map { it.id }.containsAll(listOf("upper-lower", "ppl-6", "forca-5x5")))
    }

    @Test
    fun eachPlanLandsOnTheRightWeekday() {
        val corpo = programById("corpo-12")
        assertEquals("A", slotOn(corpo, start, LocalDate.parse("2026-11-09"))!!.dayId)
        assertEquals("B", slotOn(corpo, start, LocalDate.parse("2026-11-11"))!!.dayId)
        assertEquals("Z", slotOn(corpo, start, LocalDate.parse("2026-11-14"))!!.dayId)
        assertEquals(null, slotOn(corpo, start, LocalDate.parse("2026-11-10")))

        val upper = programById("upper-lower")
        assertEquals("UA", slotOn(upper, start, LocalDate.parse("2026-11-09"))!!.dayId)
        assertEquals("LA", slotOn(upper, start, LocalDate.parse("2026-11-10"))!!.dayId)
        assertEquals("UB", slotOn(upper, start, LocalDate.parse("2026-11-12"))!!.dayId)
        assertEquals("LB", slotOn(upper, start, LocalDate.parse("2026-11-13"))!!.dayId)

        val ppl = programById("ppl-6")
        assertEquals("PU1", slotOn(ppl, start, LocalDate.parse("2026-11-09"))!!.dayId)
        assertEquals("PE2", slotOn(ppl, start, LocalDate.parse("2026-11-14"))!!.dayId)
        assertEquals(null, slotOn(ppl, start, LocalDate.parse("2026-11-15")))

        val strength = programById("forca-5x5")
        assertEquals("A", slotOn(strength, start, LocalDate.parse("2026-11-09"))!!.dayId)
        assertEquals("B", slotOn(strength, start, LocalDate.parse("2026-11-11"))!!.dayId)
        assertEquals("A", slotOn(strength, start, LocalDate.parse("2026-11-13"))!!.dayId)
        assertEquals("B", slotOn(strength, start, LocalDate.parse("2026-11-16"))!!.dayId)

        val busy = programById("semana-ocupada")
        assertEquals("A", slotOn(busy, start, LocalDate.parse("2026-11-09"))!!.dayId)
        assertEquals("B", slotOn(busy, start, LocalDate.parse("2026-11-12"))!!.dayId)
        assertEquals(2, busy.daysPerWeek)
        assertEquals(45, busy.sessionMinutes)
    }

    @Test
    fun progressionDiffersByPlan() {
        val squat = planExercise(DayKey.A, "0043")!!
        val upper = prescriptionFor(programById("upper-lower"), 5, squat, light = false)
        assertEquals(4, upper.sets)
        assertEquals("6–8", upper.reps)
        val deload = prescriptionFor(programById("upper-lower"), 7, squat, light = false)
        assertEquals(2, deload.sets)
        assertEquals("6", deload.rpe)

        val five = prescriptionFor(programById("forca-5x5"), 1, squat, light = false)
        assertEquals(5, five.sets)
        assertEquals("5", five.reps)
        val dead = programById("forca-5x5").days.first { it.id == "B" }.exercises.first { it.id == "0032" }
        assertEquals(1, prescriptionFor(programById("forca-5x5"), 1, dead, false).sets)
        assertEquals(3, prescriptionFor(programById("forca-5x5"), 6, squat, false).sets)

        val hint = progressionHint(squat, "5", List(5) { LoggedSet(60.0, 5, true) })!!
        assertEquals(5.0, hint.addKg)
        val bench = planExercise(DayKey.A, "0025")!!
        assertEquals(2.5, progressionHint(bench, "5", List(5) { LoggedSet(40.0, 5, true) })!!.addKg)
    }

    @Test
    fun oldSessionJsonStillDecodesWithoutPlanFields() {
        val legacy = """
            {"date":"2026-11-09","week":1,"day":"A","light":false,"walkInstead":false,
            "notes":"","exercises":[],"uploaded":false}
        """.trimIndent()
        val decoded = decodeTreinoSession(legacy)
        assertEquals("corpo-12", decoded.planId)
        assertEquals("Corpo inteiro 12 semanas", decoded.planName)
        assertEquals("treino_2026-11-09_A.json", decoded.fileName())
    }
}
