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
