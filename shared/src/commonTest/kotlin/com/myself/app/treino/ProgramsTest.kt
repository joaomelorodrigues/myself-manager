package com.myself.app.treino

import com.myself.app.platform.plusDays
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** The library: one gym plan and one home plan, complete and coherent. */
class ProgramsTest {
    private val start = LocalDate.parse("2026-11-09")
    private val gym = programById(GYM_PLAN_ID)
    private val home = programById(HOME_PLAN_ID)

    /** Main muscle groups a plan must train every week, with the share of each exercise's hard set. */
    private val groups: Map<String, Map<String, Double>> = mapOf(
        // Gym
        "0043" to mapOf("quadríceps" to 1.0, "glúteos" to 1.0),
        "0739" to mapOf("quadríceps" to 1.0, "glúteos" to 0.5),
        "0743" to mapOf("quadríceps" to 1.0, "glúteos" to 0.5),
        "0085" to mapOf("isquiotibiais" to 1.0, "glúteos" to 1.0),
        "0032" to mapOf("isquiotibiais" to 1.0, "glúteos" to 1.0, "costas" to 0.5),
        "0336" to mapOf("quadríceps" to 1.0, "glúteos" to 1.0),
        "0410" to mapOf("quadríceps" to 1.0, "glúteos" to 1.0),
        "0586" to mapOf("isquiotibiais" to 1.0),
        "0599" to mapOf("isquiotibiais" to 1.0),
        "0605" to mapOf("gémeos" to 1.0),
        "1385" to mapOf("gémeos" to 1.0),
        "0025" to mapOf("peito" to 1.0, "tríceps" to 0.5, "ombros" to 0.5),
        "0314" to mapOf("peito" to 1.0, "tríceps" to 0.5, "ombros" to 0.5),
        "1299" to mapOf("peito" to 1.0, "tríceps" to 0.5, "ombros" to 0.5),
        "0188" to mapOf("peito" to 1.0),
        "0405" to mapOf("ombros" to 1.0, "tríceps" to 0.5),
        "0603" to mapOf("ombros" to 1.0, "tríceps" to 0.5),
        "1456" to mapOf("ombros" to 1.0, "tríceps" to 0.5),
        "0334" to mapOf("ombros" to 1.0),
        "0178" to mapOf("ombros" to 1.0),
        "0200" to mapOf("tríceps" to 1.0),
        "0201" to mapOf("tríceps" to 1.0),
        "0194" to mapOf("tríceps" to 1.0),
        "0198" to mapOf("costas" to 1.0, "bíceps" to 0.5),
        "0017" to mapOf("costas" to 1.0, "bíceps" to 0.5),
        "0861" to mapOf("costas" to 1.0, "bíceps" to 0.5, "ombros" to 0.25),
        "1350" to mapOf("costas" to 1.0, "bíceps" to 0.5, "ombros" to 0.25),
        "0027" to mapOf("costas" to 1.0, "bíceps" to 0.5, "ombros" to 0.25),
        "0293" to mapOf("costas" to 1.0, "bíceps" to 0.5, "ombros" to 0.25),
        "0327" to mapOf("costas" to 1.0, "bíceps" to 0.5, "ombros" to 0.25),
        "0203" to mapOf("ombros" to 1.0, "costas" to 0.5),
        "2292" to mapOf("ombros" to 1.0),
        "0294" to mapOf("bíceps" to 1.0),
        "0315" to mapOf("bíceps" to 1.0),
        "0313" to mapOf("bíceps" to 1.0),
        "0276" to mapOf("core" to 1.0),
        "0472" to mapOf("core" to 1.0),
        "0175" to mapOf("core" to 1.0),
        "2135" to mapOf("core" to 1.0),
        "2133" to mapOf("core" to 0.5),
    )

    /** Hard sets per muscle group in [week], all days together. Warm-up and cool-down do not count. */
    private fun weeklySets(program: TrainingProgram, week: Int, table: Map<String, Map<String, Double>>): Map<String, Double> {
        val out = mutableMapOf<String, Double>()
        program.days.forEach { day ->
            exercisesFor(program, day.id, week).filter { it.fixed == null }.forEach { exercise ->
                val sets = prescriptionFor(program, week, exercise, light = false).sets
                table[exercise.id]?.forEach { (group, share) -> out[group] = (out[group] ?: 0.0) + sets * share }
            }
        }
        return out
    }

    private fun minutes(program: TrainingProgram, week: Int, dayId: String): Int =
        sessionSeconds(program, week, exercisesFor(program, dayId, week), light = false) / 60

    @Test
    fun libraryHasOneGymPlanAndOneHomePlan() {
        assertEquals(listOf(GYM_PLAN_ID, HOME_PLAN_ID), PROGRAMS.map { it.id })
        assertEquals(GYM_PLAN_ID, PROGRAMS.single { it.recommended }.id)
        assertFalse(gym.home)
        assertTrue(home.home)
        PROGRAMS.forEach { program ->
            assertEquals(12, program.weeks, program.id)
            assertEquals("3 dias + cardio", program.rhythm(), program.id)
            assertEquals(program.daysPerWeek, program.pattern.count { it >= 0 }, program.id)
            assertNotNull(program.dosing, program.id)
            assertTrue(program.staged, program.id)
            assertTrue(program.summary.isNotBlank() && program.summary.length <= 80, program.id)
            assertEquals(program.weeks, program.phases.last().untilWeek, program.id)
            program.phases.forEach { band -> assertTrue(band.about.isNotBlank(), "${program.id} ${band.name}") }
        }
        // Retired plans are not offered, but still resolve by id.
        assertTrue(LEGACY_PROGRAMS.none { it in PROGRAMS })
        assertEquals("upper-lower", programById("upper-lower").id)
        assertEquals(GYM_PLAN_ID, programById("nao-existe").id)
    }

    @Test
    fun bothPlansTrainMondayWednesdayFridayAndSaturday() {
        val days = (0..6).map { start.plusDays(it.toLong()) }
        assertEquals(listOf("GA", null, "GB", null, "GC", "GZ", null), days.map { slotOn(gym, start, it)?.dayId })
        assertEquals(listOf("EA", null, "EB", null, "EC", "ED", null), days.map { slotOn(home, start, it)?.dayId })
        assertEquals(LocalDate.parse("2026-11-11"), nextWorkout(gym, start, start).date)
        assertEquals("GB", nextWorkout(gym, start, start).dayId)
        assertTrue(gym.days.single { it.id == "GZ" }.zone2)
        assertTrue(home.days.none { it.zone2 })
        // Day ids never clash with an older plan's, so session files of different plans stay apart.
        val oldDays = LEGACY_PROGRAMS.flatMap { it.days }.map { it.id }.toSet()
        assertTrue(PROGRAMS.flatMap { it.days }.none { it.id in oldDays })
    }

    @Test
    fun everySessionStartsWithAWarmUpAndEndsWithAStretch() {
        PROGRAMS.forEach { program ->
            program.days.filter { !it.zone2 }.forEach { day ->
                (listOf(day.exercises) + day.stages).forEach { list ->
                    val warmUp = list.takeWhile { it.fixed != null }
                    assertEquals(2, warmUp.size, "${program.id} ${day.id}")
                    assertTrue(timedWork(warmUp.first().fixed!!.reps)!!.total >= 240, "${program.id} ${day.id} aquecimento")
                    assertNotNull(list.last().fixed, "${program.id} ${day.id} alongamento final")
                    assertTrue(list.filter { it.fixed == null }.size >= 7, "${program.id} ${day.id}")
                    assertEquals(list.size, list.map { it.id }.toSet().size, "${program.id} ${day.id} repete exercício")
                }
            }
        }
    }

    @Test
    fun sessionsLastAboutAnHourInEveryPhase() {
        PROGRAMS.forEach { program ->
            phaseWeeks(program).forEach { (band, weeks) ->
                program.days.forEach { day ->
                    weeks.forEach { week ->
                        val minutes = minutes(program, week, day.id)
                        when {
                            day.zone2 -> assertTrue(minutes in 30..45, "${program.id} ${day.id} sem. $week: $minutes min")
                            band.key == "D" -> assertTrue(minutes in 25..50, "${program.id} ${day.id} deload: $minutes min")
                            else -> assertTrue(minutes in 45..65, "${program.id} ${day.id} sem. $week (${band.name}): $minutes min")
                        }
                        val light = sessionSeconds(program, week, exercisesFor(program, day.id, week), light = true) / 60
                        assertTrue(light <= minutes, "${program.id} ${day.id} sem. $week leve")
                    }
                }
                println(
                    "${program.id} · ${band.name}: " +
                        program.days.joinToString("  ") { "${it.id} ${exercisesFor(program, it.id, weeks.first).size} ex. ${minutes(program, weeks.first, it.id)} min" },
                )
            }
            val card = programSessionSeconds(program) / 60
            assertTrue(card in 50..62, "${program.id} cartão: $card min")
        }
    }

    @Test
    fun gymWeekCoversEveryMuscleGroupWithEnoughHardSets() {
        val major = listOf("peito", "costas", "ombros", "quadríceps", "isquiotibiais", "glúteos")
        phaseWeeks(gym).forEach { (band, weeks) ->
            val sets = weeklySets(gym, weeks.first, groups)
            println("ginásio · ${band.name}: " + sets.entries.sortedBy { it.key }.joinToString(", ") { "${it.key} ${formatKg(it.value)}" })
            // Base starts near the minimum, the test week is light on purpose, the deload halves it.
            val floor = when (band.key) {
                "D" -> 5.0
                "T" -> 6.0
                "B" -> 8.0
                else -> 10.0
            }
            major.forEach { group -> assertTrue((sets[group] ?: 0.0) in floor..20.0, "${band.name} $group: ${sets[group]}") }
            listOf("bíceps", "tríceps", "gémeos", "core").forEach { group -> assertTrue((sets[group] ?: 0.0) > 0.0, "${band.name} $group") }
        }
        // Every exercise of the gym plan is in the table above, so nothing escapes the count.
        val unknown = gym.days.flatMap { it.allExercises() }.filter { it.fixed == null && it.id !in groups }
        assertTrue(unknown.isEmpty(), unknown.joinToString { it.pt })
    }

    @Test
    fun gymWeekHasEveryMovementPattern() {
        fun week(n: Int) = gym.days.flatMap { exercisesFor(gym, it.id, n) }.map { it.id }.toSet()
        listOf(1, 5, 9).forEach { n ->
            val ids = week(n)
            assertTrue(ids.any { it in setOf("0043", "0739", "0743") }, "agachamento, sem. $n")
            assertTrue(ids.any { it in setOf("0085", "0032") }, "peso morto, sem. $n")
            assertTrue(ids.any { it in setOf("0336", "0410") }, "unilateral, sem. $n")
            assertTrue(ids.any { it in setOf("0025", "0314", "1299") }, "empurrar horizontal, sem. $n")
            assertTrue(ids.any { it in setOf("0405", "0603", "1456") }, "empurrar vertical, sem. $n")
            assertTrue(ids.any { it in setOf("0861", "1350", "0027", "0293", "0327") }, "puxar horizontal, sem. $n")
            assertTrue(ids.any { it in setOf("0198", "0017") }, "puxar vertical, sem. $n")
        }
        // Compound lifts first: right after the warm-up comes a main lift.
        gym.days.filter { !it.zone2 }.forEach { day ->
            (listOf(day.exercises) + day.stages).forEach { list ->
                val lifts = list.filter { it.fixed == null }
                assertEquals(Role.P, lifts[0].role, day.id)
                assertEquals(Role.P, lifts[1].role, day.id)
                assertEquals(lifts.sortedBy { it.role.ordinal }, lifts, "${day.id}: principais, depois secundários, depois acessórios")
            }
        }
    }

    @Test
    fun dosesProgressThroughThePhases() {
        val squat = exercisesFor(gym, "GA", 1).first { it.id == "0043" }
        assertEquals(Prescription(3, "8–10", "6–7", "2 min"), prescriptionFor(gym, 1, squat, false))
        assertEquals(Prescription(4, "8–10", "7–8", "2 min"), prescriptionFor(gym, 5, squat, false))
        assertEquals(Prescription(2, "8", "6", "2 min"), prescriptionFor(gym, 8, squat, false))
        assertEquals(Prescription(4, "4–6", "8", "2–3 min"), prescriptionFor(gym, 10, squat, false))
        assertEquals(Prescription(3, "3–5", "8–9", "3 min"), prescriptionFor(gym, 12, squat, false))
        assertEquals(Prescription(2, "8–10", "6–7 (−1)", "2 min"), prescriptionFor(gym, 1, squat, light = true))
        // The warm-up keeps its dose in every phase and on a light day.
        val bike = exercisesFor(gym, "GA", 1).first()
        assertEquals(Prescription(1, "5 min", "3–4", "—"), prescriptionFor(gym, 1, bike, false))
        assertEquals(Prescription(1, "5 min", "3–4", "—"), prescriptionFor(gym, 10, bike, light = true))
        assertEquals(TimedWork(300, 1), timedWork(prescriptionFor(gym, 10, bike, false).reps))
        // Saturday's zone 2 grows: 30, 35 and 40 min.
        assertEquals(listOf("30 min", "35 min", "40 min"), listOf(1, 5, 9).map { prescriptionFor(gym, it, exercisesFor(gym, "GZ", it).single(), false).reps })
        // Strength phase: deadlift, barbell row and standing press come in.
        assertEquals("0032", exercisesFor(gym, "GB", 9).first { it.fixed == null }.id)
        assertEquals("0085", exercisesFor(gym, "GB", 8).first { it.fixed == null }.id)
        assertTrue(exercisesFor(gym, "GA", 9).any { it.id == "0027" })
        // Double progression: +5 kg on legs, +2,5 kg on the upper body.
        assertEquals(5.0, progressionHint(squat, "8–10", List(3) { LoggedSet(60.0, 10, true) })!!.addKg)
        val bench = exercisesFor(gym, "GA", 1).first { it.id == "0025" }
        assertEquals(2.5, progressionHint(bench, "8–10", List(3) { LoggedSet(40.0, 10, true) })!!.addKg)
        assertNull(progressionHint(bike, "5 min", listOf(LoggedSet(done = true, seconds = 300))))
    }

    @Test
    fun gymExercisesAreCompleteAndNeverPointAtAnother() {
        val byId = mutableMapOf<String, PlanExercise>()
        gym.days.flatMap { it.allExercises() }.forEach { exercise ->
            assertTrue(exercise.pt.isNotBlank() && exercise.pt != exercise.name, exercise.id)
            assertTrue(exercise.target.isNotBlank() && exercise.secondary.isNotBlank(), exercise.pt)
            assertTrue(exercise.steps.size in 3..6, "${exercise.pt}: ${exercise.steps.size}")
            exercise.steps.forEach { step -> assertTrue(step.trimEnd().last() in ".?!", "${exercise.pt}: $step") }
            assertTrue(exercise.gif.startsWith("${exercise.id}-") && exercise.gif.endsWith(".gif"), exercise.gif)
            // The old swap is gone: an exercise's substitute is itself, so a logged id names one exercise.
            assertEquals(exercise.id, exercise.substitute.id, exercise.pt)
            val seen = byId.getOrPut(exercise.id) { exercise }
            assertEquals(seen.pt, exercise.pt)
            assertEquals(seen.steps, exercise.steps)
        }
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
