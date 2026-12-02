package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DurationTest {
    @Test
    fun repsAndRestUseTheMiddleOfARange() {
        assertEquals(9.0, repsPerSet("8–10"))
        assertEquals(5.0, repsPerSet("5"))
        assertEquals(18.0, repsPerSet("8–10 per leg"))
        assertEquals(16.0, repsPerSet("8/side"))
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
        // A block in minutes is a timed set: 30 min + 5 s to get going.
        assertEquals(1805, exerciseSeconds(Prescription(1, "30 min", "3–4", "—")))
    }

    @Test
    fun timedSetsAreReadFromTheirSeconds() {
        assertEquals(TimedWork(30, 1), timedWork("30 s"))
        assertEquals(TimedWork(45, 1), timedWork("45 s"))
        assertEquals(TimedWork(35, 1), timedWork("30–40 s"))
        assertEquals(TimedWork(30, 2), timedWork("30 s per side"))
        assertEquals(TimedWork(30, 2), timedWork("30 s each side"))
        assertEquals(60, timedWork("30 s per side")?.total)
        assertNull(timedWork("8–10"))
        assertNull(timedWork("8–12 per leg"))
        assertNull(timedWork("8/side"))
        assertNull(timedWork("5"))
        // Minutes are timed too: the warm-up and the zone-2 cardio count down in the player.
        assertEquals(TimedWork(1800, 1), timedWork("30 min"))
        assertEquals(TimedWork(300, 1), timedWork("5 min"))
        assertEquals(TimedWork(2400, 1), timedWork("35–45 min"))
        assertEquals("5 min", timedLabel(TimedWork(300, 1)))
        assertEquals("45 s", timedLabel(TimedWork(45, 2)))
        assertEquals("90 s", timedLabel(TimedWork(90, 1)))
        assertNull(topReps("5 min"))
        // A timed set is not a rep count, and has no load to progress.
        assertNull(repsPerSet("30 s"))
        assertNull(repsPerSet("30 s per side"))
        assertNull(topReps("40 s"))
        assertNull(progressionHint(planExercise(DayKey.A, "0276")!!, "30 s", listOf(LoggedSet(10.0, 30, true))))
        assertEquals(20, restSeconds("20 s"))
    }

    @Test
    fun timedSetTimeIsWorkPlusSetupAndRest() {
        // 4 × (30 s + 5 s + 30 s) = 260 s
        assertEquals(260, exerciseSeconds(Prescription(4, "30 s", "7–8", "30 s")))
        // 3 × (2 × 30 s + 2 × 5 s + 15 s) = 255 s
        assertEquals(255, exerciseSeconds(Prescription(3, "30 s per side", "4–5", "15 s")))
        // 5 × (45 s + 5 s + 15 s) = 325 s
        assertEquals(325, exerciseSeconds(Prescription(5, "45 s", "8–9", "15 s")))
        // Reps are counted as before; a warm-up of 5 min with no rest is 305 s.
        assertEquals(513, exerciseSeconds(Prescription(3, "8–10", "6–7", "2 min")))
        assertEquals(305, exerciseSeconds(Prescription(1, "5 min", "3–4", "—")))
        assertEquals(8, lowReps("8–12"))
        assertEquals(10, lowReps("10/side"))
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
    fun everyPhaseOfBothPlansLastsAboutAnHour() {
        PROGRAMS.forEach { program ->
            phaseWeeks(program).forEach { (band, weeks) ->
                program.days.filter { !it.zone2 }.forEach { day ->
                    val minutes = sessionSeconds(program, weeks.first, exercisesFor(program, day.id, weeks.first), light = false) / 60
                    val range = if (band.key == "D") 25..65 else 45..65
                    check(minutes in range) { "${program.id} ${day.id} ${band.name}: $minutes min" }
                }
            }
            val card = programSessionSeconds(program) / 60
            println("${program.id}: $card min in week 1 (the catalogue says ${program.sessionMinutes})")
            check(card in 45..65) { "${program.id}: $card min" }
        }
        // The cards leave the easy Saturday out of the average.
        val gym = programById(GYM_PLAN_ID)
        val withZone2 = gym.days.sumOf { sessionSeconds(gym, 1, exercisesFor(gym, it.id, 1), false) } / gym.days.size
        check(programSessionSeconds(gym) > withZone2)
    }
}
