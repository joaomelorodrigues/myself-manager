package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ExerciseCueTest {
    private val program = programById("full-body-12")

    @Test
    fun readOnlyViewGetsEveryStepAndTheEquipment() {
        val bench = planExercise(DayKey.A, "0025")!!
        val cue = cueOf(bench)
        assertEquals(bench.steps, cue.steps)
        assertEquals("0025-EIeI8Vf.gif", cue.gif)
        assertEquals("Barra", cue.equip)
        assertEquals("Peitorais · tríceps, ombros", cue.muscles)
    }

    @Test
    fun playerCueMatchesThePlanExercise() {
        val session = blankSession(PLAN_START, 1, "A", false, program)
        val squat = session.exercises.first()
        assertEquals(cueOf(planExercise(DayKey.A, "0043")!!), cueFor(program, "A", squat))
        assertEquals("0043", planFor(program, "A", squat)?.id)
    }

    @Test
    fun sessionSavedWithTheOldSwapStillShowsTheSubstitute() {
        // Written by the app before "Trocar exercício" was removed: leg press in place of the squat.
        val saved = """
            {"date":"2026-11-09","week":1,"day":"A","finishedAt":"2026-11-09T19:00:00Z",
             "exercises":[{"id":"0739","name":"Leg press 45°","datasetName":"sled 45° leg press",
             "substitute":true,"sets":[{"kg":80.0,"reps":10,"done":true}]}]}
        """.trimIndent()
        val session = decodeWorkoutSession(saved)
        val logged = session.exercises.single()
        assertTrue(logged.substitute)
        assertEquals("Leg press 45°", logged.name)
        assertEquals("0043", planFor(program, "A", logged)?.id)
        val cue = cueFor(program, "A", logged)
        assertEquals("0739-10Z2DXU.gif", cue.gif)
        assertEquals("Máquina", cue.equip)
        assertTrue(decodeWorkoutSession(session.encode()).exercises.single().substitute)
    }

    @Test
    fun unknownExerciseHasNoCue() {
        val logged = LoggedExercise(id = "9999", name = "Inventado", datasetName = "made up")
        assertNull(planFor(program, "A", logged))
        assertEquals(ExerciseCue(null, "", emptyList()), cueFor(program, "A", logged))
    }

    @Test
    fun effortReadsOutOfTen() {
        assertEquals("Esforço 6–7/10", effortText("6–7"))
        assertEquals("Esforço 8/10", effortText("8"))
        assertEquals("Esforço 5–6/10", effortText("6–7 (−1)"))
        assertEquals("Esforço 6/10", effortText("7 (−1)"))
        val light = prescriptionFor(program, 1, planExercise(DayKey.A, "0043")!!, light = true)
        assertEquals("Esforço 5–6/10", effortText(light.rpe))
    }
}
