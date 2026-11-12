package com.myself.app.treino

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class HomeProgramsTest {
    private val home = PROGRAMS.filter { it.home }
    private val gym = PROGRAMS.filter { !it.home }
    private val allowedEquipment = setOf("Peso corporal", "Cadeira", "Cadeira ou banco", "Parede", "Degrau", "Toalha")

    /** Every exercise list of every day of [program]: stage 0 and each later stage. */
    private fun lists(program: TrainingProgram): List<List<PlanExercise>> =
        program.days.flatMap { day -> listOf(day.exercises) + day.stages }

    @Test
    fun libraryHasFourAtHomePlansAfterTheGymOnes() {
        assertEquals(listOf("casa-corpo", "casa-forca", "casa-hiit", "casa-core"), home.map { it.id })
        assertEquals(listOf("corpo-12", "upper-lower", "ppl-6", "forca-5x5", "semana-ocupada"), gym.map { it.id })
        assertEquals(gym + home, PROGRAMS)
        home.forEach { program ->
            assertNotNull(program.dosing, program.id)
            assertFalse(program.recommended, program.id)
            assertTrue(program.staged, program.id)
            assertEquals(program.daysPerWeek, program.pattern.count { it >= 0 }, program.id)
            // The plan page shows two lines of summary.
            assertTrue(program.summary.isNotBlank() && program.summary.length <= 80, program.id)
        }
    }

    @Test
    fun gymPlansAreUntouched() {
        gym.forEach { program ->
            assertFalse(program.home)
            assertNull(program.dosing)
            assertFalse(program.staged)
            program.days.forEach { day ->
                (1..program.weeks).forEach { week ->
                    assertEquals(day.exercises, exercisesFor(program, day.id, week), "${program.id} ${day.id} $week")
                }
                day.exercises.forEach { assertFalse(it.timed, it.pt) }
            }
        }
        val squat = planExercise(DayKey.A, "0043")!!
        assertEquals(Prescription(3, "8–10", "6–7", "2 min"), prescriptionFor(programById("corpo-12"), 1, squat, false))
        val bulgarian = planExercise(DayKey.B, "0410")!!
        assertEquals("8–10 por perna", prescriptionFor(programById("corpo-12"), 5, bulgarian, false).reps)
        val walk = PLAN_DAYS.getValue(DayKey.Z).exercises.single()
        assertEquals(Prescription(1, "30 min", "3–4", "—"), prescriptionFor(programById("corpo-12"), 1, walk, false))
    }

    @Test
    fun manyDifferentExercisesAcrossTheHomePlans() {
        val distinct = distinctHomeExercises()
        println("Exercícios diferentes em casa: ${distinct.size}")
        home.forEach { program ->
            val count = program.days.flatMap { it.allExercises() }.distinctBy { it.id }.size
            println("${program.id}: $count exercícios")
            assertTrue(count >= 18, "${program.id}: $count")
        }
        assertTrue(distinct.size >= 120, "only ${distinct.size}")
        // Later phases really change the session: at least half of each strength day is new by the last phase.
        programById("casa-forca").days.forEach { day ->
            val first = day.exercises.map { it.id }.toSet()
            val last = day.stages.last().map { it.id }.toSet()
            assertTrue((last - first).size >= 3, day.id)
        }
    }

    @Test
    fun everyExerciseIsCompleteAndInPortuguese() {
        val byId = mutableMapOf<String, PlanExercise>()
        home.flatMap { lists(it) }.flatten().forEach { exercise ->
            assertTrue(exercise.pt.isNotBlank() && exercise.pt != exercise.name, exercise.id)
            assertTrue(exercise.target.isNotBlank(), exercise.pt)
            assertTrue(exercise.secondary.isNotBlank(), exercise.pt)
            assertTrue(exercise.steps.size in 3..6, "${exercise.pt}: ${exercise.steps.size} steps")
            exercise.steps.forEach { step ->
                assertTrue(step.isNotBlank() && step.trimEnd().last() in ".?!", "${exercise.pt}: $step")
            }
            assertTrue(exercise.gif.startsWith("${exercise.id}-") && exercise.gif.endsWith(".gif"), exercise.gif)
            assertTrue(exercise.equip in allowedEquipment, "${exercise.pt}: ${exercise.equip}")
            // The same dataset id is the same exercise everywhere: name, animation and steps agree.
            val seen = byId.getOrPut(exercise.id) { exercise }
            assertEquals(seen.pt, exercise.pt, exercise.id)
            assertEquals(seen.gif, exercise.gif, exercise.id)
            assertEquals(seen.steps, exercise.steps, exercise.id)
        }
        // Gym exercises reused at home (the dead bug) keep their gym text.
        val deadBug = planExercise(DayKey.A, "0276")!!
        assertEquals(deadBug.steps, byId.getValue("0276").steps)
    }

    @Test
    fun noExerciseTwiceInOneSessionAndStagesKeepTheShape() {
        home.forEach { program ->
            program.days.forEach { day ->
                (listOf(day.exercises) + day.stages).forEachIndexed { stage, list ->
                    assertEquals(list.size, list.map { it.id }.toSet().size, "${program.id} ${day.id} stage $stage")
                    assertEquals(day.exercises.size, list.size, "${program.id} ${day.id} stage $stage")
                }
            }
            assertEquals(program.days.size, program.days.map { it.id }.toSet().size)
            program.phases.forEach { band ->
                assertTrue(program.days.all { band.stage <= it.stages.size }, "${program.id} ${band.name}")
            }
            assertEquals(program.weeks, program.phases.last().untilWeek, program.id)
        }
        // Day ids do not clash with the gym days, so session files of different plans stay apart.
        val gymDays = gym.flatMap { it.days }.map { it.id }.toSet()
        assertTrue(home.flatMap { it.days }.none { it.id in gymDays })
    }

    @Test
    fun everySessionLastsBetweenFifteenMinutesAndAnHour() {
        home.forEach { program ->
            val all = mutableListOf<Int>()
            program.days.forEach { day ->
                (1..program.weeks).forEach { week ->
                    val exercises = exercisesFor(program, day.id, week)
                    val minutes = sessionSeconds(program, week, exercises, light = false) / 60
                    assertTrue(minutes in 15..60, "${program.id} ${day.id} semana $week: $minutes min")
                    val light = sessionSeconds(program, week, exercises, light = true) / 60
                    assertTrue(light <= minutes, "${program.id} ${day.id} semana $week leve")
                    all += minutes
                }
            }
            println("${program.id}: ${programSessionSeconds(program) / 60} min na semana 1, ${all.min()}–${all.max()} min ao longo do plano")
        }
        // The interval plan stays a short session all the way through.
        val hiit = programById("casa-hiit")
        hiit.days.forEach { day ->
            (1..hiit.weeks).forEach { week ->
                val minutes = sessionSeconds(hiit, week, exercisesFor(hiit, day.id, week), light = false) / 60
                assertTrue(minutes in 20..25, "${day.id} semana $week: $minutes min")
            }
        }
    }

    @Test
    fun intervalsAndHoldsAreTimedSets() {
        val hiit = programById("casa-hiit")
        hiit.days.forEach { day ->
            day.allExercises().forEach { assertTrue(it.timed, "${it.pt} conta tempo no HIIT") }
        }
        val burpee = exercisesFor(hiit, "HB", 1).first()
        assertEquals(Prescription(4, "30 s", "7–8", "30 s"), prescriptionFor(hiit, 1, burpee, false))
        assertEquals(Prescription(4, "40 s", "8", "20 s"), prescriptionFor(hiit, 3, burpee, false))
        assertEquals(Prescription(5, "45 s", "8–9", "15 s"), prescriptionFor(hiit, 6, burpee, false))

        val core = programById("casa-core")
        val sidePlank = exercisesFor(core, "MB", 1).first()
        assertEquals("30 s por lado", prescriptionFor(core, 1, sidePlank, false).reps)
        assertEquals(TimedWork(30, 2), timedWork(prescriptionFor(core, 1, sidePlank, false).reps))
        assertEquals("40 s por lado", prescriptionFor(core, 5, sidePlank, false).reps)

        val strength = programById("casa-forca")
        val split = exercisesFor(strength, "FIA", 1).first()
        assertEquals(Prescription(4, "8–12 por perna", "7", "75 s"), prescriptionFor(strength, 1, split, false))
        val wallSit = exercisesFor(strength, "FIA", 1).first { it.id == "0624" }
        assertEquals("30 s", prescriptionFor(strength, 1, wallSit, false).reps)
        assertEquals(2, prescriptionFor(strength, 1, wallSit, light = true).sets)
    }

    @Test
    fun laterPhasesSwapInHarderVersions() {
        val strength = programById("casa-forca")
        assertEquals(listOf(0 to 1..4, 1 to 5..8, 2 to 9..12), stageWeeks(strength))
        assertEquals("0662", exercisesFor(strength, "FSA", 1).first().id) // flexão
        assertEquals("0279", exercisesFor(strength, "FSA", 5).first().id) // flexão declinada
        assertEquals("0279", exercisesFor(strength, "FSA", 8).first().id) // deload keeps the phase-2 list
        assertEquals("3294", exercisesFor(strength, "FSA", 9).first().id) // flexão arqueiro
        assertEquals("1759", exercisesFor(strength, "FIA", 12).first().id) // pistol
        assertEquals(listOf(0 to 1..3, 1 to 4..8), stageWeeks(programById("casa-corpo")))
        assertEquals(listOf(0 to 1..2, 1 to 3..4, 2 to 5..6), stageWeeks(programById("casa-hiit")))
    }

    @Test
    fun blankSessionFollowsTheWeeksPhaseAndPrefillsReps() {
        val strength = programById("casa-forca")
        val start = LocalDate.parse("2026-11-09")
        val week1 = blankSession(start, 1, "FSA", false, strength)
        assertEquals(exercisesFor(strength, "FSA", 1).map { it.id }, week1.exercises.map { it.id })
        assertEquals(exercisesFor(strength, "FSA", 9).map { it.id }, blankSession(start, 9, "FSA", false, strength).exercises.map { it.id })
        val pushUps = week1.exercises.first()
        assertEquals("Flexão", pushUps.name)
        assertEquals(4, pushUps.sets.size)
        assertTrue(pushUps.sets.all { it.reps == 8 && it.kg == null && !it.done })

        val hiit = programById("casa-hiit")
        val intervals = blankSession(start, 1, "HB", false, hiit)
        assertTrue(intervals.exercises.flatMap { it.sets }.all { it.reps == null && it.seconds == null })

        // Gym sessions still start empty.
        val gymSession = blankSession(start, 1, "A", false, programById("corpo-12"))
        assertTrue(gymSession.exercises.flatMap { it.sets }.all { it == LoggedSet() })
    }

    @Test
    fun aSessionFromAnEarlierPhaseStillFindsItsExercise() {
        val strength = programById("casa-forca")
        val start = LocalDate.parse("2026-11-09")
        // Saved in week 2 with the phase-1 push-up; read again when the plan is in phase 3.
        val saved = blankSession(start, 2, "FSA", false, strength)
        val logged = saved.exercises.first()
        val plan = planFor(strength, "FSA", logged)
        assertEquals("0662", plan?.id)
        assertEquals("0662-I4hDWkc.gif", cueFor(strength, "FSA", logged).gif)
        assertEquals("8–12", prescriptionFor(strength, saved.week, plan!!, false).reps)
        // With the week, the same id in another role is taken from that week's phase.
        val hiit = programById("casa-hiit")
        val highKnees = LoggedExercise("3221", "Joelhos altos", "half knee bends (male)")
        assertEquals(Role.S, planFor(hiit, "HA", highKnees, week = 1)?.role)
        assertEquals(Role.A, planFor(hiit, "HA", highKnees, week = 6)?.role)
        assertEquals(2, prescriptionFor(hiit, 6, planFor(hiit, "HA", highKnees, week = 6)!!, false).sets)
    }

    @Test
    fun timedSecondsAreWrittenOnlyWhenThereAreSome() {
        val gymSession = blankSession(LocalDate.parse("2026-11-09"), 1, "A", false, programById("corpo-12"))
            .let { it.copy(exercises = it.exercises.map { e -> e.copy(sets = e.sets.map { s -> s.copy(kg = 40.0, reps = 8, done = true) }) }) }
        assertFalse(gymSession.encode().contains("seconds"))
        val plank = TreinoSession(
            date = "2026-11-10", week = 1, day = "MB", planId = "casa-core", planName = "Core e mobilidade",
            exercises = listOf(LoggedExercise("0705", "Prancha lateral", "side bridge v. 2", sets = listOf(LoggedSet(done = true, seconds = 60)))),
        )
        val text = plank.encode()
        assertTrue(text.contains("\"seconds\": 60"), text)
        assertEquals(plank, decodeTreinoSession(text))
        // Files written before timed sets existed still read.
        val old = """{"date":"2026-11-09","week":1,"day":"A","exercises":[{"id":"0043","name":"x","datasetName":"y","sets":[{"kg":40.0,"reps":8,"done":true}]}]}"""
        assertNull(decodeTreinoSession(old).exercises.single().sets.single().seconds)
    }
}
