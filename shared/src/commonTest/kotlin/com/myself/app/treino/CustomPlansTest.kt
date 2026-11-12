package com.myself.app.treino

import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A plan of yours: Monday and Thursday strength, Saturday easy cardio. */
internal fun samplePlan(id: String = "meu-teste01"): CustomPlan {
    val catalog = parseCatalog(SAMPLE_CATALOG)
    fun item(exerciseId: String, sets: Int, reps: String, rest: String, note: String = "") =
        catalog.byId(exerciseId)!!.toCustomItem().copy(sets = sets, reps = reps, rest = rest, note = note)
    return CustomPlan(
        id = id,
        name = "Força 2 dias",
        weeks = 8,
        days = listOf(
            CustomDay("Uaaaaa1", weekday = 4, label = "Treino B", items = listOf(item("0289", 3, "10–12", "90 s"), item("1368", 2, "12", "60 s"))),
            CustomDay("Uaaaaa0", weekday = 1, label = "Treino A", items = listOf(item("0043", 4, "6–8", "2 min", note = "Pés à largura dos ombros"), item("0025", 3, "8–10", "2 min"), item("0464", 3, "30 s", "45 s"))),
            CustomDay("Uaaaaa2", weekday = 6, label = "Cardio", easy = true, items = listOf(item("3666", 1, "30 min", "—"))),
        ),
    )
}

class CustomPlansTest {
    @Test
    fun jsonRoundTripKeepsEverything() {
        val plans = listOf(samplePlan(), samplePlan("meu-teste02").copy(weeks = null, deleted = true, copiedFrom = GYM_PLAN_ID))
        val text = encodeCustomPlans(plans)
        assertEquals(plans, decodeCustomPlans(text))
        // "deleted" and "copiedFrom" stay out of the file while they say nothing.
        val single = encodeCustomPlans(listOf(samplePlan()))
        assertFalse(single.contains("deleted"))
        assertFalse(single.contains("copiedFrom"))
    }

    @Test
    fun unknownFieldsAreIgnored() {
        val text = """{"version": 1, "plans": [{"id": "meu-x", "name": "X", "future": 3, "days": [{"id": "U1", "weekday": 2, "label": "A", "items": [{"exerciseId": "0025", "name": "Bench", "extra": true}]}]}]}"""
        val plan = decodeCustomPlans(text).single()
        assertEquals(12, plan.weeks)
        assertEquals("10–12", plan.days.single().items.single().reps)
    }

    @Test
    fun becomesATrainingProgramWithItsWeekdays() {
        val program = samplePlan().toProgram()
        assertTrue(program.custom)
        assertEquals(listOf("Uaaaaa0", "Uaaaaa1", "Uaaaaa2"), program.days.map { it.id })
        assertEquals(listOf("Treino A", "Treino B", "Cardio"), program.days.map { it.label })
        assertEquals(listOf("Segunda", "Quinta", "Sábado"), program.days.map { it.weekdayName })
        // Monday-first: Monday → day 0, Thursday → day 1, Saturday → day 2.
        assertEquals(listOf(0, -1, -1, 1, -1, 2, -1), program.pattern)
        assertEquals(8, program.weeks)
        assertEquals(3, program.daysPerWeek)
        assertEquals("2 dias + cardio", program.rhythm())
        assertEquals(1, program.phases.size)
        assertTrue(program.days[2].zone2)
        assertEquals("Seg", sessionChipLabel(program, "Uaaaaa0"))
        assertEquals("Segunda, quinta e sábado · 6 exercícios.", program.summary)
    }

    @Test
    fun withoutAnEndItRunsForYears() {
        val program = samplePlan().copy(weeks = null).toProgram()
        assertEquals(ENDLESS_WEEKS, program.weeks)
        assertEquals("Sem fim", program.weeksChip())
        assertEquals("8 sem.", samplePlan().toProgram().weeksChip())
        // Week 60 still has its sessions.
        val start = LocalDate(2026, 11, 16)
        val later = start.plusDays(7 * 60)
        assertEquals("Uaaaaa0", slotOn(program, start, later)?.dayId)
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
        assertEquals("Pés à largura dos ombros", squat.note)
        assertTrue(squat.legs)
        assertEquals("Barbell full squat", squat.pt)
        assertEquals("Glúteos", squat.target)
    }

    @Test
    fun aDoseCopiedWithItsEffortGetsLighterToo() {
        val plan = samplePlan().let { plan ->
            plan.copy(days = plan.days.map { day -> day.copy(items = day.items.map { it.copy(rpe = "7") }) })
        }
        val program = plan.toProgram()
        val squat = program.days[0].exercises[0]
        assertEquals("7 (−1)", prescriptionFor(program, 1, squat, light = true).rpe)
        assertEquals("Esforço 6/10", effortText(prescriptionFor(program, 1, squat, light = true).rpe))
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
            id = "meu-casa",
            name = "Casa",
            days = listOf(CustomDay("U1", 2, "A", listOf(catalog.byId("0464")!!.toCustomItem(), catalog.byId("9999")!!.toCustomItem()))),
        )
        assertTrue(bodyWeight.toProgram().home)
    }

    @Test
    fun aGymDayForNutritionIsAStrengthDay() {
        val codes = com.myself.app.nutri.gymDayCodes(samplePlan().toProgram())
        assertEquals(setOf("Seg", "Qui"), codes)
    }

    @Test
    fun aSessionOfYourPlanHasTheSetsYouWrote() {
        val program = samplePlan().toProgram()
        val session = blankSession(LocalDate(2026, 11, 16), 1, "Uaaaaa0", false, program)
        assertEquals(program.id, session.planId)
        assertEquals("Força 2 dias", session.planName)
        assertEquals(listOf(4, 3, 3), session.exercises.map { it.sets.size })
        assertEquals(listOf("0043", "0025", "0464"), session.exercises.map { it.id })
        assertEquals("treino_2026-11-16_Uaaaaa0.json", session.fileName())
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
        assertEquals("Peitorais", catalog.byId("0025")!!.toCustomItem().target)
        assertEquals("tríceps, ombros", catalog.byId("0025")!!.toCustomItem().secondary)
    }

    @Test
    fun repsAndRestAreWrittenTheWayThePlayerReadsThem() {
        assertEquals("8–10", normalizeReps("8-10"))
        assertEquals("8–10", normalizeReps(" 8 - 10 "))
        assertEquals("30 s", normalizeReps("30s"))
        assertEquals("30 s", normalizeReps("30 seg"))
        assertEquals("30 s por lado", normalizeReps("30s por lado"))
        assertEquals("5 min", normalizeReps("5min"))
        assertEquals("12", normalizeReps("12"))
        assertEquals("8/lado", normalizeReps("8/lado"))
        assertEquals("90 s", normalizeRest("90"))
        assertEquals("2 min", normalizeRest("2min"))
        assertEquals("—", normalizeRest(""))
        assertEquals("—", normalizeRest("0"))
        assertEquals("60–90 s", normalizeRest("60-90"))
        assertTrue(validReps("30 s por lado"))
        assertFalse(validReps("muitas"))
        // What the normalised text means to the timer and the duration.
        assertEquals(TimedWork(30, 2), timedWork(normalizeReps("30s por lado")))
        assertEquals(90, restSeconds(normalizeRest("90")))
    }

    @Test
    fun problemsSayWhatIsMissing() {
        assertTrue(planProblems(samplePlan()).isEmpty())
        val empty = blankCustomPlan()
        assertEquals(listOf("Dá um nome ao plano.", "Escolhe pelo menos um dia da semana."), planProblems(empty))
        val noExercises = PlanEdits.toggleWeekday(empty.copy(name = "X"), 3)
        assertEquals(listOf("Treino A ainda não tem exercícios."), planProblems(noExercises))
        val badReps = samplePlan().let { plan ->
            plan.copy(days = plan.days.map { day -> day.copy(items = day.items.map { it.copy(reps = "?") }) })
        }
        assertTrue(planProblems(badReps).first().startsWith("Treino A: escreve as repetições ou o tempo de"))
    }

    @Test
    fun duplicatingTheGymPlanCopiesItsDaysExercisesAndDoses() {
        val gym = programById(GYM_PLAN_ID)
        val copy = duplicateProgram(gym, week = 4)
        assertEquals("${gym.name} (cópia)", copy.name)
        assertEquals(12, copy.weeks)
        assertEquals(GYM_PLAN_ID, copy.copiedFrom)
        assertTrue(copy.id.startsWith(CUSTOM_PLAN_PREFIX))
        assertEquals(listOf(1, 3, 5, 6), copy.days.map { it.weekday })
        assertEquals(listOf("Treino A", "Treino B", "Treino C", "Zona 2"), copy.days.map { it.label })
        assertTrue(copy.days.last().easy)
        val program = copy.toProgram()
        assertEquals(gym.pattern.map { it >= 0 }, program.pattern.map { it >= 0 })
        // Same exercises and doses as the gym plan in week 4 (phase 2).
        gym.days.forEachIndexed { index, day ->
            val original = exercisesFor(gym, day.id, 4)
            val copied = program.days[index].exercises
            assertEquals(original.map { it.id }, copied.map { it.id })
            original.zip(copied).forEach { (a, b) ->
                assertEquals(prescriptionFor(gym, 4, a, false), prescriptionFor(program, 1, b, false), a.id)
                assertEquals(a.pt, b.pt)
                assertEquals(a.gif, b.gif)
            }
            assertEquals(sessionSeconds(gym, 4, original, false), sessionSeconds(program, 1, copied, false))
        }
        assertEquals(com.myself.app.nutri.gymDayCodes(gym), com.myself.app.nutri.gymDayCodes(program))
        assertTrue(planProblems(copy).isEmpty())
    }

    @Test
    fun duplicatingTheHomePlanKeepsItWithoutLoads() {
        val home = programById(HOME_PLAN_ID)
        val program = duplicateProgram(home, week = 1).toProgram()
        assertTrue(program.home)
        assertEquals(home.days.map { it.label }, program.days.map { it.label })
    }

    @Test
    fun editsToDaysAndExercises() {
        val catalog = parseCatalog(SAMPLE_CATALOG)
        var plan = blankCustomPlan().copy(name = "X")
        plan = PlanEdits.toggleWeekday(plan, 5)
        plan = PlanEdits.toggleWeekday(plan, 1)
        assertEquals(listOf(1, 5), plan.days.map { it.weekday })
        assertEquals(listOf("Treino B", "Treino A"), plan.days.map { it.label })
        val friday = plan.days.first { it.weekday == 5 }
        plan = PlanEdits.addExercises(plan, friday.id, listOf(catalog.byId("0025")!!, catalog.byId("0043")!!, catalog.byId("0025")!!))
        // Each exercise once per day.
        assertEquals(listOf("0025", "0043"), plan.days.first { it.id == friday.id }.items.map { it.exerciseId })
        plan = PlanEdits.addExercises(plan, friday.id, listOf(catalog.byId("0043")!!, catalog.byId("0464")!!))
        assertEquals(listOf("0025", "0043", "0464"), plan.days.first { it.id == friday.id }.items.map { it.exerciseId })
        plan = PlanEdits.moveItem(plan, friday.id, 2, -1)
        assertEquals(listOf("0025", "0464", "0043"), plan.days.first { it.id == friday.id }.items.map { it.exerciseId })
        assertEquals(plan, PlanEdits.moveItem(plan, friday.id, 0, -1))
        plan = PlanEdits.removeItem(plan, friday.id, 0)
        assertEquals(listOf("0464", "0043"), plan.days.first { it.id == friday.id }.items.map { it.exerciseId })
        // Moving Friday's day to Monday swaps it with Monday's.
        val monday = plan.days.first { it.weekday == 1 }
        plan = PlanEdits.updateDay(plan, friday.id, "Pernas", 1, easy = false)
        assertEquals(1, plan.days.first { it.id == friday.id }.weekday)
        assertEquals(5, plan.days.first { it.id == monday.id }.weekday)
        assertEquals("Pernas", plan.days.first { it.id == friday.id }.label)
        // Duplicating takes the next free weekday and a new label.
        val copied = duplicateDay(plan, plan.days.first { it.id == friday.id }, nextFreeWeekday(plan, 1)!!)
        val copy = copied.days.first { it.id != friday.id && it.id != monday.id }
        assertEquals(2, copy.weekday)
        // "Treino A" is free again: Friday's day is called "Pernas" now.
        assertEquals("Treino A", copy.label)
        assertEquals(plan.days.first { it.id == friday.id }.items, copy.items)
        // Untoggling a weekday removes its day.
        assertEquals(2, PlanEdits.toggleWeekday(copied, 2).days.size)
    }

    @Test
    fun noFreeWeekdayLeftMeansNoDuplicate() {
        var plan = blankCustomPlan()
        (1..7).forEach { plan = PlanEdits.toggleWeekday(plan, it) }
        assertNull(nextFreeWeekday(plan, 3))
        assertEquals("Treino G", plan.days.last().label)
    }

    @Test
    fun cleaningWritesRepsAndRestForThePlayer() {
        val plan = samplePlan().let { plan ->
            plan.copy(name = "  Força  ", days = plan.days.map { day -> day.copy(items = day.items.map { it.copy(reps = "8-10", rest = "90", sets = 0) }) })
        }
        val cleaned = PlanEdits.cleaned(plan)
        assertEquals("Força", cleaned.name)
        cleaned.days.flatMap { it.items }.forEach {
            assertEquals("8–10", it.reps)
            assertEquals("90 s", it.rest)
            assertEquals(1, it.sets)
        }
        assertNotNull(cleaned.toProgram())
    }
}
