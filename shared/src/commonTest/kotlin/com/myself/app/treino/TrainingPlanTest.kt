package com.myself.app.treino

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TrainingPlanTest {
    @Test
    fun weekAndDayFollowTheMondayStart() {
        assertEquals(1 to DayKey.A, selectionFor(LocalDate.parse("2026-11-09")))
        assertEquals(1 to DayKey.B, selectionFor(LocalDate.parse("2026-11-10")))
        assertEquals(1 to DayKey.C, selectionFor(LocalDate.parse("2026-11-13")))
        assertEquals(1 to DayKey.Z, selectionFor(LocalDate.parse("2026-11-14")))
        assertEquals(2 to DayKey.A, selectionFor(LocalDate.parse("2026-11-15")))
        assertEquals(8 to DayKey.A, selectionFor(LocalDate.parse("2026-12-28")))
        assertEquals("DL", phaseOf(8).key)
        assertEquals(12 to DayKey.Z, selectionFor(LocalDate.parse("2027-01-31")))
        assertEquals(12 to DayKey.Z, selectionFor(LocalDate.parse("2027-02-02")))
        assertEquals(1 to DayKey.A, selectionFor(LocalDate.parse("2026-11-01")))
        assertEquals(LocalDate.parse("2026-11-09"), TreinoViewModel.dateFor(1, DayKey.A))
        assertEquals(LocalDate.parse("2026-11-11"), TreinoViewModel.dateFor(1, DayKey.B))
        assertEquals(LocalDate.parse("2026-12-28"), TreinoViewModel.dateFor(8, DayKey.A))
    }

    @Test
    fun prescriptionsMatchThePhaseTableIncludingLightAndDeload() {
        val squat = planExercise(DayKey.A, "0043")!!
        val phase1 = prescription(1, squat, DayKey.A, light = false)
        assertEquals(3, phase1.sets)
        assertEquals("8–10", phase1.reps)
        assertEquals("6–7", phase1.rpe)
        val light = prescription(1, squat, DayKey.A, light = true)
        assertEquals(2, light.sets)
        assertEquals("6–7 (−1)", light.rpe)
        val hyper = prescription(5, squat, DayKey.A, light = false)
        assertEquals(4, hyper.sets)
        assertEquals("6–8", hyper.reps)
        val deload = prescription(8, squat, DayKey.A, light = false)
        assertEquals(2, deload.sets)
        assertEquals("6", deload.rpe)
        val split = planExercise(DayKey.B, "0410")!!
        assertEquals("8–10 por perna", prescription(5, split, DayKey.B, false).reps)
        val zone = prescription(9, PLAN_DAYS.getValue(DayKey.Z).exercises.single(), DayKey.Z, false)
        assertEquals("40 min", zone.reps)
        assertEquals("30 min", prescription(9, PLAN_DAYS.getValue(DayKey.Z).exercises.single(), DayKey.Z, true).reps)
    }

    @Test
    fun progressionAddsTwoAndAHalfUpperAndFiveOnLegs() {
        val bench = planExercise(DayKey.A, "0025")!!
        val squat = planExercise(DayKey.A, "0043")!!
        val topBench = List(3) { LoggedSet(kg = 40.0, reps = 10, done = true) }
        val benchHint = progressionHint(bench, "8–10", topBench)!!
        assertEquals(2.5, benchHint.addKg)
        assertTrue(benchHint.message.contains("42,5"))
        val short = listOf(
            LoggedSet(kg = 60.0, reps = 10, done = true),
            LoggedSet(kg = 60.0, reps = 8, done = true),
            LoggedSet(kg = 60.0, reps = 10, done = true),
        )
        val keep = progressionHint(squat, "8–10", short)!!
        assertNull(keep.addKg)
        assertTrue(keep.message.contains("Mantém"))
        val legs = progressionHint(squat, "8–10", List(3) { LoggedSet(60.0, 10, true) })!!
        assertEquals(5.0, legs.addKg)
        assertNull(progressionHint(bench, "30 min", topBench))
        assertNull(progressionHint(bench, "8–10", listOf(LoggedSet(40.0, 10, done = false))))
    }

    @Test
    fun sessionJsonRoundTripKeepsSetsAndFileName() {
        val session = TreinoSession(
            date = "2026-11-09",
            week = 1,
            day = "A",
            light = true,
            durationMinutes = 48,
            sleepHours = 5.5,
            exercises = listOf(
                LoggedExercise(
                    id = "0043",
                    name = "Agachamento com barra",
                    datasetName = "barbell full squat",
                    sets = listOf(LoggedSet(kg = 20.0, reps = 8, done = true), LoggedSet(kg = 20.0, reps = 8, done = false)),
                ),
            ),
            finishedAt = "2026-11-09T19:10:00+00:00",
        )
        val encoded = session.encode()
        assertTrue(encoded.contains("\"datasetName\": \"barbell full squat\""))
        assertTrue(encoded.contains("\"light\": true"))
        val decoded = decodeTreinoSession(encoded)
        assertEquals(session.exercises, decoded.exercises)
        assertEquals("treino_2026-11-09_A.json", decoded.fileName())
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
