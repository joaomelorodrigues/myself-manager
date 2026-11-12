package com.myself.app.treino

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DurationTest {
    @Test
    fun repsAndRestUseTheMiddleOfARange() {
        assertEquals(9.0, repsPerSet("8–10"))
        assertEquals(5.0, repsPerSet("5"))
        assertEquals(18.0, repsPerSet("8–10 por perna"))
        assertEquals(16.0, repsPerSet("8/lado"))
        assertNull(repsPerSet("30 min"))
        assertEquals(150, restMiddleSeconds("2–3 min"))
        assertEquals(75, restMiddleSeconds("60–90 s"))
        assertEquals(120, restMiddleSeconds("2 min"))
        assertEquals(0, restMiddleSeconds("—"))
    }

    @Test
    fun exerciseTimeIsSetsTimesWorkSetupAndRest() {
        // 3 × (9 reps × 4 s + 15 s + 120 s) = 513 s
        assertEquals(513, exerciseSeconds(Prescription(3, "8–10", "6–7", "2 min")))
        assertEquals(1800, exerciseSeconds(Prescription(1, "30 min", "3–4", "—")))
    }

    @Test
    fun timedSetsAreReadFromTheirSeconds() {
        assertEquals(TimedWork(30, 1), timedWork("30 s"))
        assertEquals(TimedWork(45, 1), timedWork("45 s"))
        assertEquals(TimedWork(35, 1), timedWork("30–40 s"))
        assertEquals(TimedWork(30, 2), timedWork("30 s por lado"))
        assertEquals(60, timedWork("30 s por lado")?.total)
        assertNull(timedWork("8–10"))
        assertNull(timedWork("8–12 por perna"))
        assertNull(timedWork("8/lado"))
        assertNull(timedWork("5"))
        assertNull(timedWork("30 min"))
        // A timed set is not a rep count, and has no load to progress.
        assertNull(repsPerSet("30 s"))
        assertNull(repsPerSet("30 s por lado"))
        assertNull(topReps("40 s"))
        assertNull(progressionHint(planExercise(DayKey.A, "0276")!!, "30 s", listOf(LoggedSet(10.0, 30, true))))
        assertEquals(20, restSeconds("20 s"))
    }

    @Test
    fun timedSetTimeIsWorkPlusSetupAndRest() {
        // 4 × (30 s + 5 s + 30 s) = 260 s
        assertEquals(260, exerciseSeconds(Prescription(4, "30 s", "7–8", "30 s")))
        // 3 × (2 × 30 s + 2 × 5 s + 15 s) = 255 s
        assertEquals(255, exerciseSeconds(Prescription(3, "30 s por lado", "4–5", "15 s")))
        // 5 × (45 s + 5 s + 15 s) = 325 s
        assertEquals(325, exerciseSeconds(Prescription(5, "45 s", "8–9", "15 s")))
        // Reps and minutes are counted as before.
        assertEquals(513, exerciseSeconds(Prescription(3, "8–10", "6–7", "2 min")))
        assertEquals(1800, exerciseSeconds(Prescription(1, "30 min", "3–4", "—")))
        assertEquals(8, lowReps("8–12"))
        assertEquals(10, lowReps("10/lado"))
        assertNull(lowReps("30 s"))
        assertNull(lowReps("30 min"))
    }

    @Test
    fun labels() {
        assertEquals("≈ 9 min", durationLabel(513))
        assertEquals("≈ 1 min", durationLabel(10))
        assertEquals("≈ 1 h 05", durationLabel(3900))
    }

    @Test
    fun everyProgramHasARealisticSessionLength() {
        PROGRAMS.forEach { program ->
            val minutes = programSessionSeconds(program) / 60
            println("${program.id}: $minutes min (catalog says ${program.sessionMinutes})")
            check(minutes in 20..90) { "${program.id}: $minutes min" }
        }
    }
}
