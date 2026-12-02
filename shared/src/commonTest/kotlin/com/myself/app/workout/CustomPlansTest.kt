package com.myself.app.workout

import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A plan of yours: two strength workouts and one of easy cardio, in that order. */
internal fun samplePlan(id: String = "my-test01"): CustomPlan {
    val catalog = parseCatalog(SAMPLE_CATALOG)
    fun item(exerciseId: String, sets: Int, reps: String, rest: String, note: String = "") =
        catalog.byId(exerciseId)!!.toCustomItem().copy(sets = sets, reps = reps, rest = rest, note = note)
    return CustomPlan(
        id = id,
        name = "Strength 2 days",
        weeks = 8,
        days = listOf(
            CustomDay("Uaaaaa0", label = "Workout A", items = listOf(item("0043", 4, "6–8", "2 min", note = "Feet shoulder-width apart"), item("0025", 3, "8–10", "2 min"), item("0464", 3, "30 s", "45 s"))),
            CustomDay("Uaaaaa1", label = "Workout B", items = listOf(item("0289", 3, "10–12", "90 s"), item("1368", 2, "12", "60 s"))),
            CustomDay("Uaaaaa2", label = "Cardio", easy = true, items = listOf(item("3666", 1, "30 min", "—"))),
        ),
    )
}

class CustomPlansTest {
    @Test
    fun jsonRoundTripKeepsEverything() {
        val plans = listOf(samplePlan(), samplePlan("my-test02").copy(weeks = null, deleted = true, copiedFrom = GYM_PLAN_ID))
        val text = encodeCustomPlans(plans)
        assertEquals(plans, decodeCustomPlans(text))
        // "deleted" and "copiedFrom" stay out of the file while they say nothing.
        val single = encodeCustomPlans(listOf(samplePlan()))
        assertFalse(single.contains("deleted"))
        assertFalse(single.contains("copiedFrom"))
    }

    /** Files from before workouts left the weekdays still read: their "weekday" is ignored. */
    @Test
    fun unknownFieldsAreIgnored() {
        val text = """{"version": 1, "plans": [{"id": "my-x", "name": "X", "future": 3, "days": [{"id": "U1", "weekday": 2, "label": "A", "items": [{"exerciseId": "0025", "name": "Bench", "extra": true}]}]}]}"""
        val plan = decodeCustomPlans(text).single()
        assertEquals(12, plan.weeks)
        assertEquals("10–12", plan.days.single().items.single().reps)
    }

    /** A plan saved before December 2026 has the Portuguese default name: it reads as "My plan". */
    @Test
    fun theOldDefaultNameReadsInEnglish() {
        val text = """{"version": 1, "plans": [{"id": "my-x", "name": "O meu plano", "days": []}, {"id": "my-y", "name": "Legs", "days": []}]}"""
        assertEquals(listOf(PLAN_NAME, "Legs"), decodeCustomPlans(text).map { it.name })
        assertEquals("My plan", PLAN_NAME)
    }

    @Test
    fun becomesATrainingProgramWithItsWorkoutsInOrder() {
        val program = samplePlan().toProgram()
        assertTrue(program.custom)
        assertEquals(listOf("Uaaaaa0", "Uaaaaa1", "Uaaaaa2"), program.days.map { it.id })
        assertEquals(listOf("Workout A", "Workout B", "Cardio"), program.days.map { it.label })
        // No weekdays: you pick the workout.
        assertTrue(program.days.all { it.weekdayName.isEmpty() })
        assertTrue(program.pattern.isEmpty())
        // Always the current plan: it never ends, whatever an older file says.
        assertEquals(ENDLESS_WEEKS, program.weeks)
        assertEquals(3, program.daysPerWeek)
        assertEquals("3 workouts", program.rhythm())
        assertEquals(1, program.phases.size)
        assertTrue(program.days[2].zone2)
        assertEquals("3 workouts · 6 exercises.", program.summary)
        assertEquals("1 workout", workoutCount(1))
    }

    @Test
    fun withoutAnEndItRunsForYears() {
        val program = samplePlan().copy(weeks = null).toProgram()
        assertEquals(ENDLESS_WEEKS, program.weeks)
        assertEquals("No end", program.weeksChip())
        assertEquals(ENDLESS_WEEKS, samplePlan().toProgram().weeks)
        // Week 61 is still a week of the plan.
        val start = LocalDate(2026, 11, 16)
        assertEquals(61, weekOf(start, start.plusDays(7 * 60), program.weeks))
    }

    @Test
    fun eachExerciseKeepsItsOwnDose() {
        val program = samplePlan().toProgram()
        val squat = program.days[0].exercises[0]
        assertEquals(Prescription(4, "6–8", "", "2 min"), prescriptionFor(program, 1, squat, light = false))
        // The same in any week: one phase.
        assertEquals(Prescription(4, "6–8", "", "2 min"), prescriptionFor(program, 7, squat, light = false))
        // A light day drops a set; two sets stay two.
        assertEquals(3, prescriptionFor(program, 1, squat, light = true).sets)
        val curl = program.days[1].exercises[1]
        assertEquals(2, prescriptionFor(program, 1, curl, light = true).sets)
        val plank = program.days[0].exercises[2]
        assertTrue(plank.timed)
        assertFalse(squat.timed)
        assertEquals("Feet shoulder-width apart", squat.note)
        assertTrue(squat.legs)
        assertEquals("Barbell full squat", squat.title)
        assertEquals("Glutes", squat.target)
    }

    @Test
    fun aDoseCopiedWithItsEffortGetsLighterToo() {
        val plan = samplePlan().let { plan ->
            plan.copy(days = plan.days.map { day -> day.copy(items = day.items.map { it.copy(rpe = "7") }) })
        }
        val program = plan.toProgram()
        val squat = program.days[0].exercises[0]
        assertEquals("7 (−1)", prescriptionFor(program, 1, squat, light = true).rpe)
        assertEquals("Effort 6/10", effortText(prescriptionFor(program, 1, squat, light = true).rpe))
        // Without an effort, there is no effort chip (and none on a light day either).
        val plain = samplePlan().toProgram()
        val plainSquat = plain.days[0].exercises[0]
        assertNull(effortTextOrNull(prescriptionFor(plain, 1, plainSquat, light = false).rpe))
        assertNull(effortTextOrNull(prescriptionFor(plain, 1, plainSquat, light = true).rpe))
    }

    @Test
    fun durationsComeFromTheDoses() {
        val program = samplePlan().toProgram()
        val day = program.days[0]
        val expected = samplePlan().days.first { it.id == day.id }.items.sumOf { exerciseSeconds(it.dose()) }
        assertEquals(expected, sessionSeconds(program, 1, day.exercises, light = false))
        // The card leaves the easy cardio day out of the average.
        val strength = program.days.filter { !it.zone2 }
        assertEquals(strength.sumOf { sessionSeconds(program, 1, it.exercises, false) } / strength.size, programSessionSeconds(program))
        assertEquals(programSessionSeconds(program) / 60, program.sessionMinutes)
        // 3 × 30 s plank: 30 s + 5 s set-up + 45 s rest per set.
        assertEquals(3 * (30 + 5 + 45), exerciseSeconds(day.exercises[2].dose!!))
    }

    @Test
    fun onlyBodyWeightMeansNoLoads() {
        assertFalse(samplePlan().toProgram().home)
        val catalog = parseCatalog(SAMPLE_CATALOG)
        val bodyWeight = CustomPlan(
            id = "my-home",
            name = "Home",
            days = listOf(CustomDay("U1", "A", listOf(catalog.byId("0464")!!.toCustomItem(), catalog.byId("9999")!!.toCustomItem()))),
        )
        assertTrue(bodyWeight.toProgram().home)
    }

    @Test
    fun aSessionOfYourPlanHasTheSetsYouWrote() {
        val program = samplePlan().toProgram()
        val session = blankSession(LocalDate(2026, 11, 16), 1, "Uaaaaa0", false, program)
        assertEquals(program.id, session.planId)
        assertEquals("Strength 2 days", session.planName)
        assertEquals(listOf(4, 3, 3), session.exercises.map { it.sets.size })
        assertEquals(listOf("0043", "0025", "0464"), session.exercises.map { it.id })
        assertEquals("workout_2026-11-16_Uaaaaa0.json", session.fileName())
    }

    @Test
    fun theWeeklyChartFollowsAPlanPastWeekTwelve() {
        val program = samplePlan().copy(weeks = null).toProgram()
        val done = { week: Int ->
            blankSession(LocalDate(2026, 11, 16), week, "Uaaaaa0", false, program).let { s ->
                s.copy(finishedAt = "x", exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = true, kg = 20.0, reps = 10) }) })
            }
        }
        assertEquals(12, weeklyVolume(listOf(done(3))).size)
        val long = weeklyVolume(listOf(done(3), done(20)))
        assertEquals(20, long.size)
        assertTrue(long.last().second > 0)
        assertEquals(20, weeklySets(listOf(done(20))).size)
    }

    @Test
    fun aCatalogueExerciseStartsWithADoseThatSuitsIt() {
        val catalog = parseCatalog(SAMPLE_CATALOG)
        assertEquals(Triple(3, "10–12", "60 s"), catalog.byId("0025")!!.toCustomItem().let { Triple(it.sets, it.reps, it.rest) })
        assertEquals(Triple(3, "30 s", "45 s"), catalog.byId("0464")!!.toCustomItem().let { Triple(it.sets, it.reps, it.rest) })
        assertEquals(Triple(1, "10 min", "—"), catalog.byId("3666")!!.toCustomItem().let { Triple(it.sets, it.reps, it.rest) })
        assertEquals("Chest", catalog.byId("0025")!!.toCustomItem().target)
        assertEquals("triceps, shoulders", catalog.byId("0025")!!.toCustomItem().secondary)
    }

    @Test
    fun repsAndRestAreWrittenTheWayThePlayerReadsThem() {
        assertEquals("8–10", normalizeReps("8-10"))
        assertEquals("8–10", normalizeReps(" 8 - 10 "))
        assertEquals("30 s", normalizeReps("30s"))
        assertEquals("30 s", normalizeReps("30 sec"))
        assertEquals("30 s", normalizeReps("30 seconds"))
        assertEquals("30 s per side", normalizeReps("30s per side"))
        assertEquals("5 min", normalizeReps("5min"))
        assertEquals("12", normalizeReps("12"))
        assertEquals("8/side", normalizeReps("8/side"))
        assertEquals("90 s", normalizeRest("90"))
        assertEquals("2 min", normalizeRest("2min"))
        assertEquals("—", normalizeRest(""))
        assertEquals("—", normalizeRest("0"))
        assertEquals("60–90 s", normalizeRest("60-90"))
        assertTrue(validReps("30 s per side"))
        assertFalse(validReps("lots"))
        // What the normalised text means to the timer and the duration.
        assertEquals(TimedWork(30, 2), timedWork(normalizeReps("30s per side")))
        assertEquals(90, restSeconds(normalizeRest("90")))
    }

    @Test
    fun problemsSayWhatIsMissing() {
        assertTrue(planProblems(samplePlan()).isEmpty())
        // A new plan starts with an empty "Workout A".
        val blank = blankCustomPlan()
        assertEquals(listOf("Workout A"), blank.days.map { it.label })
        // Nothing to name: the plan is the plan.
        assertEquals(PLAN_NAME, blank.name)
        assertEquals(listOf("Workout A has no exercises yet."), planProblems(blank))
        assertEquals(listOf("Add at least one workout."), planProblems(blank.copy(name = "X", days = emptyList())))
        val unnamed = samplePlan().let { plan -> plan.copy(days = plan.days.mapIndexed { i, day -> if (i == 1) day.copy(label = " ") else day }) }
        assertEquals(listOf("Give workout 2 a name."), planProblems(PlanEdits.cleaned(unnamed)))
        val badReps = samplePlan().let { plan ->
            plan.copy(days = plan.days.map { day -> day.copy(items = day.items.map { it.copy(reps = "?") }) })
        }
        assertTrue(planProblems(badReps).first().startsWith("Workout A: write the reps or time for"))
    }

    @Test
    fun editsToWorkoutsAndExercises() {
        val catalog = parseCatalog(SAMPLE_CATALOG)
        var plan = PlanEdits.addDay(blankCustomPlan().copy(name = "X"))
        assertEquals(listOf("Workout A", "Workout B"), plan.days.map { it.label })
        val b = plan.days[1]
        plan = PlanEdits.addExercises(plan, b.id, listOf(catalog.byId("0025")!!, catalog.byId("0043")!!, catalog.byId("0025")!!))
        // Each exercise once per workout.
        assertEquals(listOf("0025", "0043"), plan.days.first { it.id == b.id }.items.map { it.exerciseId })
        plan = PlanEdits.addExercises(plan, b.id, listOf(catalog.byId("0043")!!, catalog.byId("0464")!!))
        assertEquals(listOf("0025", "0043", "0464"), plan.days.first { it.id == b.id }.items.map { it.exerciseId })
        plan = PlanEdits.moveItem(plan, b.id, 2, -1)
        assertEquals(listOf("0025", "0464", "0043"), plan.days.first { it.id == b.id }.items.map { it.exerciseId })
        assertEquals(plan, PlanEdits.moveItem(plan, b.id, 0, -1))
        plan = PlanEdits.removeItem(plan, b.id, 0)
        assertEquals(listOf("0464", "0043"), plan.days.first { it.id == b.id }.items.map { it.exerciseId })
        // A new name changes nothing else: no other workout moves or appears.
        plan = PlanEdits.updateDay(plan, b.id, "Legs", easy = false)
        assertEquals(listOf("Workout A", "Legs"), plan.days.map { it.label })
        // Moving changes the order, which the suggestion follows.
        plan = PlanEdits.moveDay(plan, b.id, -1)
        assertEquals(listOf("Legs", "Workout A"), plan.days.map { it.label })
        assertEquals(plan, PlanEdits.moveDay(plan, b.id, -1))
        // A copy comes right after its workout, with the next free name ("Workout B").
        val copied = duplicateDay(plan, plan.days.first { it.id == b.id })
        assertEquals(listOf("Legs", "Workout B", "Workout A"), copied.days.map { it.label })
        assertEquals(copied.days[0].items, copied.days[1].items)
        assertTrue(copied.days[1].id != b.id)
        // Cleaning keeps the order you chose.
        assertEquals(copied.days.map { it.id }, PlanEdits.cleaned(copied).days.map { it.id })
    }

    @Test
    fun newWorkoutsTakeTheNextFreeName() {
        var plan = blankCustomPlan()
        repeat(6) { plan = PlanEdits.addDay(plan) }
        assertEquals("Workout G", plan.days.last().label)
        assertEquals(7, plan.days.map { it.id }.distinct().size)
    }

    @Test
    fun cleaningWritesRepsAndRestForThePlayer() {
        val plan = samplePlan().let { plan ->
            plan.copy(name = "  Strength  ", days = plan.days.map { day -> day.copy(items = day.items.map { it.copy(reps = "8-10", rest = "90", sets = 0) }) })
        }
        val cleaned = PlanEdits.cleaned(plan)
        assertEquals("Strength", cleaned.name)
        cleaned.days.flatMap { it.items }.forEach {
            assertEquals("8–10", it.reps)
            assertEquals("90 s", it.rest)
            assertEquals(1, it.sets)
        }
        assertNotNull(cleaned.toProgram())
    }
}
