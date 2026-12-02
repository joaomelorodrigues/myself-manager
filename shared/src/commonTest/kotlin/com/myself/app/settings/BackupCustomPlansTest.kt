package com.myself.app.settings

import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import com.myself.app.workout.ActivePlan
import com.myself.app.workout.CustomPlanRegistry
import com.myself.app.workout.CustomPlanStore
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.WorkoutStore
import com.myself.app.workout.programById
import com.myself.app.workout.samplePlan
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupCustomPlansTest {
    @BeforeTest
    fun setUp() {
        CustomPlanRegistry.clear()
    }

    @AfterTest
    fun tearDown() {
        CustomPlanRegistry.clear()
        restoreFileSystem()
    }

    @Test
    fun yourPlansGoThereAndBack() {
        val plans = listOf(samplePlan(), samplePlan("meu-teste02").copy(name = "Apagado", deleted = true))
        val session = WorkoutSession(date = "2026-11-16", week = 1, day = "Uaaaaa0", finishedAt = "2026-11-16T19:00:00Z", planId = "meu-teste01", planName = "Força 2 dias")
        val file = BackupFile(
            workouts = listOf(session),
            activePlan = ActivePlan("meu-teste01", "2026-11-16"),
            customPlans = plans,
        )
        val parsed = parseBackup(encodeBackup(file))
        assertEquals(plans, parsed.customPlans)
        assertEquals(file, parsed)

        val root = useFakeFileSystem()
        restoreWorkout(root, parsed)
        assertEquals(plans, CustomPlanStore(root).all())
        // The active plan of yours is known straight away, and stays active.
        assertEquals("meu-teste01", WorkoutStore(root).readActive()?.planId)
        assertEquals("Força 2 dias", programById("meu-teste01").name)
        assertEquals(listOf(session), WorkoutStore(root).list())
        assertTrue(importSummary(parsed, needsPassword = false).contains("1 plano teu"))
    }

    @Test
    fun anOldBackupKeepsThePlansOnThePhone() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val old = parseBackup("""{"version": 2, "treinos": [], "activePlan": {"planId": "meu-teste01", "start": "2026-11-09"}}""")
        assertNull(old.customPlans)
        restoreWorkout(root, old)
        assertEquals(listOf("meu-teste01"), CustomPlanStore(root).all().map { it.id })
        assertEquals("meu-teste01", WorkoutStore(root).readActive()?.planId)
        // One made with the gym plan that left the app: your plan stays the plan.
        restoreWorkout(root, parseBackup("""{"version": 2, "treinos": [], "activePlan": {"planId": "ginasio-12", "start": "2026-11-09"}}"""))
        assertEquals("meu-teste01", WorkoutStore(root).readActive()?.planId)
        assertEquals("Cópia importada: 0 treinos, 0 registos da Mente, 0 contactos.", importSummary(old, needsPassword = false))
    }

    @Test
    fun aBackupWithOnlyYourPlansIsAccepted() {
        val text = encodeBackup(BackupFile(customPlans = listOf(samplePlan()))).let { full ->
            // Strip it down to the version and the plans, as a hand-made file would be.
            val plans = full.substringAfter("\"customPlans\":").trim().removeSuffix("}").trim()
            """{"version": 2, "customPlans": $plans}"""
        }
        val parsed = parseBackup(text)
        assertEquals(listOf(samplePlan()), parsed.customPlans)
    }

    @Test
    fun anEmptyListOfPlansReplacesThePhonesPlans() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        restoreWorkout(root, BackupFile(customPlans = emptyList()))
        assertTrue(CustomPlanStore(root).all().isEmpty())
        assertTrue(CustomPlanRegistry.livePrograms().isEmpty())
    }
}
