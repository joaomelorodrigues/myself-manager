package com.myself.app.treino

import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import com.myself.app.platform.delete
import com.myself.app.platform.readText
import com.myself.app.platform.writeText
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The ready-made plans left the app: only plans of yours can be trained. A phone that had a
 * ready-made (or an older retired) plan active is left without a plan, and everything saved with
 * those plans still reads.
 */
class PlanMigrationTest {
    private val today = LocalDate.parse("2026-11-12")

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    @Test
    fun readyMadeAndRetiredPlansLeaveNoActivePlan() {
        val ids = listOf(GYM_PLAN_ID, HOME_PLAN_ID) + LEGACY_PROGRAMS.map { it.id }
        ids.forEach { id -> assertNull(migrateActive(ActivePlan(id, "2026-11-09"), today), id) }
        // An id the app never had (a newer backup, a typo) and a plan of yours that is gone: no plan either.
        assertNull(migrateActive(ActivePlan("plano-x", "2026-11-09"), today))
        assertNull(migrateActive(ActivePlan("meu-apagado", "2026-11-09"), today))
        // Saved sessions still find a plan for any id (their exercises, their day names).
        assertEquals(GYM_PLAN_ID, programById("plano-x").id)
        assertEquals(HOME_PLAN_ID, programById(HOME_PLAN_ID).id)
    }

    @Test
    fun theStoreReadsAReadyMadePlanAsNoPlan() {
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        // As an earlier version wrote it, with the gym plan active after a retired one.
        (root / "treino-active.json").writeText("""{"planId":"ginasio-12","start":"2026-11-09","replaced":"upper-lower"}""")
        assertNull(store.readActive(today))
        // A backup made with a retired plan id imports as no plan too.
        store.writeActive(ActivePlan("casa-forca", "2026-11-09"))
        assertNull(store.readActive(today))
        // Workouts saved with the gym plan, and no file at all: still no plan.
        (root / "treino-active.json").delete()
        store.save(TreinoSession(date = "2026-11-10", week = 1, day = "GA", planId = GYM_PLAN_ID, finishedAt = "x"))
        assertNull(store.readActive(today))
        assertFalse((root / "treino-active.json").readText().contains(GYM_PLAN_ID))
        assertEquals(1, store.list().size)
    }

    @Test
    fun aSessionOfARemovedPlanStillLoadsWithItsExercises() {
        // Saved with the upper/lower plan, day "Inferior A": squat and leg press in the same session.
        val saved = """
            {"date":"2026-11-10","week":1,"day":"LA","finishedAt":"2026-11-10T19:00:00+00:00",
             "planId":"upper-lower","planName":"Superior / inferior","durationMinutes":52,
             "exercises":[
               {"id":"0043","name":"Agachamento com barra","datasetName":"barbell full squat","sets":[{"kg":60.0,"reps":8,"done":true}]},
               {"id":"0739","name":"Leg press 45°","datasetName":"sled 45° leg press","sets":[{"kg":120.0,"reps":10,"done":true}]}
             ]}
        """.trimIndent()
        val session = decodeTreinoSession(saved)
        val (squat, legPress) = session.exercises
        // The leg press is the leg press, not the squat that once listed it as its swap.
        assertEquals("0739", sessionExercise(session, legPress)?.id)
        assertEquals("0043", sessionExercise(session, squat)?.id)
        assertEquals("0739-10Z2DXU.gif", sessionCue(session, legPress).gif)
        assertEquals("Máquina", sessionCue(session, legPress).equip)
        assertTrue(sessionCue(session, legPress).steps.isNotEmpty())
        assertEquals("0739", planFor(programById("upper-lower"), "LA", legPress)?.id)
        assertEquals("Inferior A", programById(session.planId).days.first { it.id == session.day }.label)
        // Summary and progress read the sets as before.
        assertEquals(60.0 * 8 + 120.0 * 10, sessionVolume(session), 0.01)
        assertEquals(2, recap(session, emptyList()).setsDone)
        assertEquals(listOf("Agachamento com barra" to 60.0, "Leg press 45°" to 120.0).toSet(), bestLifts(listOf(session)).toSet())
    }

    @Test
    fun aSessionOfAnUnknownPlanFindsItsExerciseById() {
        val session = TreinoSession(
            date = "2026-11-10", week = 1, day = "XX", planId = "plano-que-nunca-existiu", finishedAt = "x",
            exercises = listOf(
                LoggedExercise("0410", "Agachamento búlgaro", "dumbbell single leg split squat"),
                LoggedExercise("3294", "Flexão arqueiro", "archer push up"),
                LoggedExercise("9999", "Inventado", "made up"),
            ),
        )
        assertEquals("0410-qx4fgX7.gif", sessionCue(session, session.exercises[0]).gif)
        assertEquals("3294-A9qxk2F.gif", sessionCue(session, session.exercises[1]).gif)
        assertNull(sessionCue(session, session.exercises[2]).gif)
        assertNull(sessionExercise(session, session.exercises[2]))
    }

    @Test
    fun everyExerciseEverPlannedStillHasItsDefinition() {
        val legacyIds = LEGACY_PROGRAMS.flatMap { it.days }.flatMap { it.allExercises() }.map { it.id }.toSet()
        assertTrue(legacyIds.size >= 150, "${legacyIds.size}")
        legacyIds.forEach { id ->
            val exercise = exerciseById(id)
            assertNotNull(exercise, id)
            assertEquals(id, exercise.id)
            assertTrue(exercise.pt.isNotBlank() && exercise.steps.isNotEmpty() && exercise.gif.isNotBlank(), id)
        }
        // Old swaps: their own definition when the app has one, otherwise the exercise they replaced.
        assertEquals("0739", exerciseById("0739")?.id)
        assertEquals("0798", exerciseById("0798")?.id)
    }

    @Test
    fun progressAndCalendarKeepTheOldWorkouts() {
        val gym = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val sets = listOf(LoggedSet(60.0, 8, true))
        val history = listOf(
            TreinoSession(date = "2026-11-09", week = 1, day = "A", finishedAt = "a", exercises = listOf(LoggedExercise("0043", "Agachamento com barra", "squat", sets = sets))),
            TreinoSession(date = "2026-11-11", week = 1, day = "UB", planId = "upper-lower", finishedAt = "b", exercises = listOf(LoggedExercise("0314", "Supino inclinado com halteres", "x", sets = sets))),
            TreinoSession(date = "2026-11-10", week = 1, day = "FIA", planId = "casa-forca", finishedAt = "c"),
            TreinoSession(date = "2026-11-02", week = 12, day = "A", finishedAt = "d", exercises = listOf(LoggedExercise("0043", "Agachamento com barra", "squat", sets = sets))),
        )
        // Old gym sessions from the start date count for the gym plan; the home one and the earlier block do not.
        assertEquals(listOf("2026-11-09", "2026-11-11"), sessionsOfPlan(history, gym, start).map { it.date }.sorted())
        assertEquals(960.0, weeklyVolume(sessionsOfPlan(history, gym, start))[0].second, 0.01)
        // The calendar marks the days trained, whatever plan the workout was saved with.
        assertEquals(listOf("2026-11-02", "2026-11-09", "2026-11-10", "2026-11-11"), trainedCalendar(history).map { it.date.toString() }.sorted())
    }
}
