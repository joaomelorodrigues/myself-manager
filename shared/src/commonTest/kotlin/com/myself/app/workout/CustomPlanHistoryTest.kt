package com.myself.app.workout

import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Sessions saved with a plan of yours keep their exercises after the plan changes or goes. */
class CustomPlanHistoryTest {
    private val monday = LocalDate(2026, 11, 16)

    @BeforeTest
    fun setUp() {
        CustomPlanRegistry.clear()
        Catalog.install(parseCatalog(SAMPLE_CATALOG))
    }

    @AfterTest
    fun tearDown() {
        CustomPlanRegistry.clear()
        Catalog.install(null)
        restoreFileSystem()
    }

    /** Treino A of the sample plan, finished with every set done. */
    private fun finishedSession(): WorkoutSession {
        val program = programById("meu-teste01")
        val blank = blankSession(monday, 1, "Uaaaaa0", false, program)
        return blank.copy(
            startedAt = "2026-11-16T18:00:00Z",
            finishedAt = "2026-11-16T19:00:00Z",
            exercises = blank.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(done = true, kg = 40.0, reps = 8) }) },
        )
    }

    private fun assertResolves(session: WorkoutSession) {
        val names = session.exercises.map { sessionExercise(session, it)?.pt }
        assertEquals(listOf("Barbell full squat", "Barbell bench press", "Front plank"), names)
        val gifs = session.exercises.map { sessionCue(session, it).gif }
        assertEquals(listOf("0043-qXTaZnJ.gif", "0025-EIeI8Vf.gif", "0464-CCCCCCC.gif"), gifs)
        session.exercises.forEach { assertTrue(sessionCue(session, it).steps.isNotEmpty(), it.id) }
        assertEquals(listOf(4, 3, 3), session.exercises.map { it.sets.size })
    }

    @Test
    fun whileThePlanIsThere() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val session = finishedSession()
        WorkoutStore(root).save(session)
        assertResolves(WorkoutStore(root).list().single())
        // The note of your plan reaches the exercise view.
        assertEquals("Pés à largura dos ombros", sessionCue(session, session.exercises[0]).note)
    }

    @Test
    fun afterTheExerciseLeftThePlan() {
        val root = useFakeFileSystem()
        val store = CustomPlanStore(root)
        store.save(samplePlan())
        val session = finishedSession()
        val edited = samplePlan().let { plan ->
            plan.copy(days = plan.days.map { day -> if (day.id == "Uaaaaa0") day.copy(items = day.items.drop(1)) else day })
        }
        store.save(edited)
        assertEquals(2, programById("meu-teste01").days[0].exercises.size)
        assertResolves(session)
    }

    @Test
    fun afterThePlanWasDeleted() {
        val root = useFakeFileSystem()
        val store = CustomPlanStore(root)
        store.save(samplePlan())
        val session = finishedSession()
        WorkoutStore(root).save(session)
        store.delete("meu-teste01", keepForHistory = true)
        assertResolves(session)
        // The day keeps its name in the summary.
        assertEquals("Treino A", programById(session.planId).days.first { it.id == session.day }.label)
    }

    @Test
    fun withNoTraceOfThePlanTheCatalogueAnswers() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val session = finishedSession()
        // Another phone, restored from the NAS without the plan (or a plan deleted for good).
        CustomPlanStore(root).delete("meu-teste01", keepForHistory = false)
        CustomPlanRegistry.clear()
        assertResolves(session)
        val squat = sessionExercise(session, session.exercises[0])
        assertNotNull(squat)
        assertEquals("Glúteos", squat.target)
        assertEquals("Barra", squat.equip)
        // Progress and records still read the loads by exercise id.
        assertEquals(listOf("2026-11-16" to 40.0), topWeight(listOf(session), "0043"))
    }
}
