package com.myself.app.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** The home plan: body weight and, at most, a chair, a wall, a step or a towel. */
class HomeProgramsTest {
    private val home = programById(HOME_PLAN_ID)
    private val allowedEquipment = setOf("Body weight", "Chair", "Chair or bench", "Wall", "Step", "Towel")

    /** Every exercise list of every day: stage 0 and each later stage. */
    private fun lists(program: TrainingProgram): List<List<PlanExercise>> =
        program.days.flatMap { day -> listOf(day.exercises) + day.stages }

    @Test
    fun onlyBodyWeightAndHouseholdThings() {
        lists(home).flatten().forEach { exercise ->
            assertTrue(exercise.equip in allowedEquipment, "${exercise.title}: ${exercise.equip}")
        }
        assertTrue(home.home)
        assertFalse(home.recommended)
    }

    @Test
    fun manyDifferentExercisesAndHarderVersionsLater() {
        val distinct = PROGRAMS.filter { it.home }.flatMap { plan -> plan.days.flatMap { it.allExercises() } }.distinctBy { it.id }
        println("Different exercises at home: ${distinct.size}")
        assertTrue(distinct.size >= 60, "only ${distinct.size}")
        // Later phases really change the strength days: at least four moves are new by the last phase.
        home.days.filter { it.id != "ED" }.forEach { day ->
            val first = day.exercises.map { it.id }.toSet()
            val last = day.stages.last().map { it.id }.toSet()
            assertTrue((last - first).size >= 4, day.id)
        }
        assertEquals("0662", exercisesFor(home, "EA", 1).first { it.fixed == null && it.id != "2368" }.id) // push-up
        assertEquals("2368", exercisesFor(home, "EA", 1)[2].id) // split squat
        assertEquals("3533", exercisesFor(home, "EA", 4)[2].id) // Bulgarian split squat
        assertEquals("3533", exercisesFor(home, "EA", 8)[2].id) // the deload keeps the phase-2 list
        assertEquals("1759", exercisesFor(home, "EA", 9)[2].id) // pistol
        assertEquals("3294", exercisesFor(home, "EA", 12)[3].id) // archer push-up
    }

    @Test
    fun everyWeekHasEachMovementPattern() {
        val squat = setOf("2368", "3533", "1759", "3470", "1460", "3582", "1685", "0514", "3543")
        val push = setOf("0662", "0279", "3294", "1311", "0699", "0258", "0259", "0283", "1306")
        val pull = setOf("3165", "3161", "3167")
        val hinge = setOf("0668", "3523", "3645", "3561", "1466")
        listOf(1, 5, 9, 12).forEach { week ->
            home.days.filter { it.id != "ED" }.forEach { day ->
                val ids = exercisesFor(home, day.id, week).map { it.id }
                assertTrue(ids.any { it in squat }, "${day.id} week $week: legs")
                assertTrue(ids.any { it in push }, "${day.id} week $week: push")
                assertTrue(ids.any { it in pull }, "${day.id} week $week: pull")
                assertTrue(ids.any { it in hinge }, "${day.id} week $week: hinge")
            }
        }
    }

    @Test
    fun everyExerciseIsCompleteAndTitled() {
        val byId = mutableMapOf<String, PlanExercise>()
        lists(home).flatten().forEach { exercise ->
            assertTrue(exercise.title.isNotBlank() && exercise.title != exercise.name, exercise.id)
            assertTrue(exercise.target.isNotBlank(), exercise.title)
            assertTrue(exercise.secondary.isNotBlank(), exercise.title)
            assertTrue(exercise.steps.size in 3..6, "${exercise.title}: ${exercise.steps.size} steps")
            exercise.steps.forEach { step ->
                assertTrue(step.isNotBlank() && step.trimEnd().last() in ".?!", "${exercise.title}: $step")
            }
            assertTrue(exercise.gif.startsWith("${exercise.id}-") && exercise.gif.endsWith(".gif"), exercise.gif)
            // The same dataset id is the same exercise everywhere: name, animation and steps agree.
            val seen = byId.getOrPut(exercise.id) { exercise }
            assertEquals(seen.title, exercise.title, exercise.id)
            assertEquals(seen.gif, exercise.gif, exercise.id)
            assertEquals(seen.steps, exercise.steps, exercise.id)
        }
        // Gym exercises reused at home (the dead bug) keep their gym text.
        val deadBug = planExercise(DayKey.A, "0276")!!
        assertEquals(deadBug.steps, byId.getValue("0276").steps)
    }

    @Test
    fun noExerciseTwiceInOneSessionAndStagesKeepTheShape() {
        home.days.forEach { day ->
            (listOf(day.exercises) + day.stages).forEachIndexed { stage, list ->
                assertEquals(list.size, list.map { it.id }.toSet().size, "${day.id} stage $stage")
                assertEquals(day.exercises.size, list.size, "${day.id} stage $stage")
            }
        }
        assertEquals(home.days.size, home.days.map { it.id }.toSet().size)
        home.phases.forEach { band ->
            assertTrue(home.days.all { band.stage <= it.stages.size }, band.name)
        }
    }

    @Test
    fun intervalsAndHoldsAreTimedSets() {
        val cardio = home.days.single { it.id == "ED" }
        cardio.allExercises().forEach { assertTrue(it.timed, "${it.title} is timed on the cardio day") }
        val jacks = exercisesFor(home, "ED", 1).first { it.fixed == null }
        assertEquals(Prescription(5, "30 s", "7–8", "30 s"), prescriptionFor(home, 1, jacks, false))
        val star = exercisesFor(home, "ED", 5).first { it.fixed == null }
        assertEquals(Prescription(5, "40 s", "8", "20 s"), prescriptionFor(home, 5, star, false))
        assertEquals(Prescription(5, "45 s", "8–9", "15 s"), prescriptionFor(home, 10, star, false))

        val sidePlank = exercisesFor(home, "EB", 1).first { it.id == "0705" }
        assertEquals("30 s per side", prescriptionFor(home, 1, sidePlank, false).reps)
        assertEquals(TimedWork(30, 2), timedWork(prescriptionFor(home, 1, sidePlank, false).reps))
        assertEquals("40 s per side", prescriptionFor(home, 5, sidePlank, false).reps)

        val split = exercisesFor(home, "EA", 1)[2]
        assertEquals(Prescription(3, "8–12 per leg", "7", "75 s"), prescriptionFor(home, 1, split, false))
        assertEquals(Prescription(4, "8–12 per leg", "8", "75 s"), prescriptionFor(home, 5, split, false))
        assertEquals(2, prescriptionFor(home, 1, split, light = true).sets)
        // The warm-up is the same in every phase: 4 min, then 30 s per side.
        assertEquals(listOf("4 min", "30 s per side"), exercisesFor(home, "EA", 10).take(2).map { prescriptionFor(home, 10, it, false).reps })
    }

    @Test
    fun blankSessionFollowsTheWeeksPhaseAndPrefillsReps() {
        val start = LocalDate.parse("2026-11-09")
        val week1 = blankSession(start, 1, "EA", false, home)
        assertEquals(exercisesFor(home, "EA", 1).map { it.id }, week1.exercises.map { it.id })
        assertEquals(exercisesFor(home, "EA", 9).map { it.id }, blankSession(start, 9, "EA", false, home).exercises.map { it.id })
        val pushUps = week1.exercises.first { it.id == "0662" }
        assertEquals("Push-up", pushUps.name)
        assertEquals(3, pushUps.sets.size)
        assertTrue(pushUps.sets.all { it.reps == 8 && it.kg == null && !it.done })
        // Warm-up and intervals are timed: no reps to prefill.
        assertTrue(week1.exercises.take(2).flatMap { it.sets }.all { it.reps == null && it.seconds == null })
        val intervals = blankSession(start, 1, "ED", false, home)
        assertTrue(intervals.exercises.flatMap { it.sets }.all { it.reps == null && it.seconds == null })

        // Gym sessions start with no load, and the reps at the bottom of the range too.
        val gym = programById(GYM_PLAN_ID)
        val gymSession = blankSession(start, 1, "GA", false, gym)
        gymSession.exercises.forEach { logged ->
            val plan = planFor(gym, "GA", logged, 1)!!
            val reps = if (plan.timed) null else lowReps(prescriptionFor(gym, 1, plan, false).reps)
            assertTrue(logged.sets.all { it == LoggedSet(reps = reps) }, logged.name)
        }
        assertTrue(gymSession.exercises.flatMap { it.sets }.any { it.reps != null })
    }

    @Test
    fun aSessionFromAnEarlierPhaseStillFindsItsExercise() {
        val start = LocalDate.parse("2026-11-09")
        // Saved in week 2 with the phase-1 push-up; read again when the plan is in phase 3.
        val saved = blankSession(start, 2, "EA", false, home)
        val logged = saved.exercises.first { it.id == "0662" }
        val plan = planFor(home, "EA", logged)
        assertEquals("0662", plan?.id)
        assertEquals("0662-I4hDWkc.gif", cueFor(home, "EA", logged).gif)
        assertEquals("8–12", prescriptionFor(home, saved.week, plan!!, false).reps)
        // With the week, the same id in another role is taken from that week's phase.
        val jumpSquat = LoggedExercise("0514", "Jump squat", "jump squat")
        assertFalse(planFor(home, "EC", jumpSquat, week = 5)!!.timed)
        assertTrue(planFor(home, "ED", jumpSquat, week = 10)!!.timed)
    }

    @Test
    fun timedSecondsAreWrittenOnlyWhenThereAreSome() {
        val gymSession = blankSession(LocalDate.parse("2026-11-09"), 1, "GA", false, programById(GYM_PLAN_ID))
            .let { it.copy(exercises = it.exercises.drop(2).map { e -> e.copy(sets = e.sets.map { s -> s.copy(kg = 40.0, reps = 8, done = true) }) }) }
        assertFalse(gymSession.encode().contains("seconds"))
        val plank = WorkoutSession(
            date = "2026-11-10", week = 1, day = "EB", planId = HOME_PLAN_ID, planName = home.name,
            exercises = listOf(LoggedExercise("0705", "Side plank", "side bridge v. 2", sets = listOf(LoggedSet(done = true, seconds = 60)))),
        )
        val text = plank.encode()
        assertTrue(text.contains("\"seconds\": 60"), text)
        assertEquals(plank, decodeWorkoutSession(text))
        // Files written before timed sets existed still read.
        val old = """{"date":"2026-11-09","week":1,"day":"A","exercises":[{"id":"0043","name":"x","datasetName":"y","sets":[{"kg":40.0,"reps":8,"done":true}]}]}"""
        assertNull(decodeWorkoutSession(old).exercises.single().sets.single().seconds)
        assertNotNull(decodeWorkoutSession(old))
    }
}
