package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrainingPlanTest {
    @Test
    fun prescriptionsMatchThePhaseTableIncludingLightAndDeload() {
        val squat = planExercise(DayKey.A, "0043")!!
        val phase1 = phasePrescription("F1", squat, light = false, zone2 = false)
        assertEquals(3, phase1.sets)
        assertEquals("8–10", phase1.reps)
        assertEquals("6–7", phase1.rpe)
        val light = phasePrescription("F1", squat, light = true, zone2 = false)
        assertEquals(2, light.sets)
        assertEquals("6–7 (−1)", light.rpe)
        val hyper = phasePrescription("F2", squat, light = false, zone2 = false)
        assertEquals(4, hyper.sets)
        assertEquals("6–8", hyper.reps)
        val deload = phasePrescription("DL", squat, light = false, zone2 = false)
        assertEquals(2, deload.sets)
        assertEquals("6", deload.rpe)
        val split = planExercise(DayKey.B, "0410")!!
        assertEquals("8–10 per leg", phasePrescription("F2", split, light = false, zone2 = false).reps)
        val walk = PLAN_DAYS.getValue(DayKey.Z).exercises.single()
        assertEquals("40 min", phasePrescription("F3", walk, light = false, zone2 = true).reps)
        assertEquals("30 min", phasePrescription("F3", walk, light = true, zone2 = true).reps)
    }

    @Test
    fun progressionAddsTwoAndAHalfUpperAndFiveOnLegs() {
        val bench = planExercise(DayKey.A, "0025")!!
        val squat = planExercise(DayKey.A, "0043")!!
        val topBench = List(3) { LoggedSet(kg = 40.0, reps = 10, done = true) }
        val benchHint = progressionHint(bench, "8–10", topBench)!!
        assertEquals(2.5, benchHint.addKg)
        assertTrue(benchHint.message.contains("42.5"))
        val short = listOf(
            LoggedSet(kg = 60.0, reps = 10, done = true),
            LoggedSet(kg = 60.0, reps = 8, done = true),
            LoggedSet(kg = 60.0, reps = 10, done = true),
        )
        val keep = progressionHint(squat, "8–10", short)!!
        assertNull(keep.addKg)
        assertTrue(keep.message.contains("Keep"))
        val legs = progressionHint(squat, "8–10", List(3) { LoggedSet(60.0, 10, true) })!!
        assertEquals(5.0, legs.addKg)
        assertNull(progressionHint(bench, "30 min", topBench))
        assertNull(progressionHint(bench, "8–10", listOf(LoggedSet(40.0, 10, done = false))))
    }

    @Test
    fun sessionJsonRoundTripKeepsSetsAndFileName() {
        val session = WorkoutSession(
            date = "2026-11-09",
            week = 1,
            day = "A",
            light = true,
            durationMinutes = 48,
            sleepHours = 5.5,
            exercises = listOf(
                LoggedExercise(
                    id = "0043",
                    name = "Barbell squat",
                    datasetName = "barbell full squat",
                    sets = listOf(LoggedSet(kg = 20.0, reps = 8, done = true), LoggedSet(kg = 20.0, reps = 8, done = false)),
                ),
            ),
            finishedAt = "2026-11-09T19:10:00+00:00",
        )
        val encoded = session.encode()
        assertTrue(encoded.contains("\"datasetName\": \"barbell full squat\""))
        assertTrue(encoded.contains("\"light\": true"))
        val decoded = decodeWorkoutSession(encoded)
        assertEquals(session.exercises, decoded.exercises)
        assertEquals("workout_2026-11-09_A.json", decoded.fileName())
        assertEquals(5.5, decoded.sleepHours)
        assertFalse(decoded.uploaded)
    }

    @Test
    fun readinessUsesSleepHrvAndRestingHeartRate() {
        val one = Readiness(sleepHours = 5.4, hrvMs = 60.0, restingHr = 50)
        assertTrue(one.suggestLight)
        assertFalse(one.suggestWalk)
        val two = Readiness(sleepHours = 5.0, hrvMs = 40.0, restingHr = null)
        assertTrue(two.suggestWalk)
        assertEquals(2, two.signals.size)
        val rested = Readiness(7.5, 70.0, 49)
        assertTrue(rested.signals.isEmpty())
    }
}
