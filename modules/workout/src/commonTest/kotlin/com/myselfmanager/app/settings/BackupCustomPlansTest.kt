package com.myselfmanager.app.settings

import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import com.myselfmanager.app.workout.ActivePlan
import com.myselfmanager.app.workout.CustomPlanRegistry
import com.myselfmanager.app.workout.CustomPlanStore
import com.myselfmanager.app.workout.WorkoutBackup
import com.myselfmanager.app.workout.WorkoutBackupSection
import com.myselfmanager.app.workout.WorkoutModule
import com.myselfmanager.app.workout.WorkoutSession
import com.myselfmanager.app.workout.WorkoutStore
import com.myselfmanager.app.workout.programById
import com.myselfmanager.app.workout.restoreWorkout
import com.myselfmanager.app.workout.samplePlan
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BackupCustomPlansTest {
    // The app installs its modules as it starts; a test without the app installs this one here.
    init {
        Modules.install(listOf(WorkoutModule))
    }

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
        val plans = listOf(samplePlan(), samplePlan("my-test02").copy(name = "Deleted", deleted = true))
        val session = WorkoutSession(date = "2026-11-16", week = 1, day = "Uaaaaa0", finishedAt = "2026-11-16T19:00:00Z", planId = "my-test01", planName = "Strength 2 days")
        val file = workoutFile(WorkoutBackup(listOf(session), ActivePlan("my-test01", "2026-11-16"), plans))
        val parsed = parseBackup(encodeBackup(file))
        assertEquals(plans, parsed.workout()?.customPlans)
        assertEquals(file, parsed)

        val root = useFakeFileSystem()
        restoreWorkout(root, parsed.workout()!!)
        assertEquals(plans, CustomPlanStore(root).all())
        // The active plan of yours is known straight away, and stays active.
        assertEquals("my-test01", WorkoutStore(root).readActive()?.planId)
        assertEquals("Strength 2 days", programById("my-test01").name)
        assertEquals(listOf(session), WorkoutStore(root).list())
        assertTrue(importSummary(parsed).contains("1 plan of yours"))
    }

    @Test
    fun anOldBackupKeepsThePlansOnThePhone() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val old = parseBackup("""{"version": 2, "workouts": [], "activePlan": {"planId": "my-test01", "start": "2026-11-09"}}""")
        assertNull(old.workout()?.customPlans)
        restoreWorkout(root, old.workout()!!)
        assertEquals(listOf("my-test01"), CustomPlanStore(root).all().map { it.id })
        assertEquals("my-test01", WorkoutStore(root).readActive()?.planId)
        // One made with the gym plan that left the app: your plan stays the plan.
        restoreWorkout(root, parseBackup("""{"version": 2, "workouts": [], "activePlan": {"planId": "ginasio-12", "start": "2026-11-09"}}""").workout()!!)
        assertEquals("my-test01", WorkoutStore(root).readActive()?.planId)
        // Mind and Network were not in the file, so the line does not count them.
        assertEquals("Backup imported: 0 workouts.", importSummary(old))
    }

    @Test
    fun aBackupWithOnlyYourPlansIsAccepted() {
        val text = encodeBackup(workoutFile(WorkoutBackup(customPlans = listOf(samplePlan())))).let { full ->
            // Strip it down to the version and the plans, as a hand-made file would be.
            val plans = full.substringAfter("\"customPlans\":").trim().removeSuffix("}").trim()
            """{"version": 2, "customPlans": $plans}"""
        }
        val parsed = parseBackup(text)
        assertEquals(listOf(samplePlan()), parsed.workout()?.customPlans)
    }

    @Test
    fun aBackupWithOnlyYourPlansKeepsTheWorkoutsAndTheActivePlan() {
        val root = useFakeFileSystem()
        val session = WorkoutSession(date = "2026-11-16", week = 1, day = "Uaaaaa0", finishedAt = "2026-11-16T19:00:00Z", planId = "my-test01", planName = "Strength 2 days")
        restoreWorkout(root, WorkoutBackup(listOf(session), ActivePlan("my-test01", "2026-11-16"), listOf(samplePlan())))
        val file = parseBackup("""{"version": 2, "customPlans": []}""")
        restoreWorkout(root, file.workout()!!.copy(customPlans = listOf(samplePlan())))
        assertEquals(listOf(session), WorkoutStore(root).list())
        assertEquals(ActivePlan("my-test01", "2026-11-16"), WorkoutStore(root).readActive())
        assertEquals("Backup imported.", importSummary(file))
        // Nor does one with only workouts start the plan again.
        restoreWorkout(root, parseBackup("""{"version": 2, "workouts": []}""").workout()!!)
        assertEquals(ActivePlan("my-test01", "2026-11-16"), WorkoutStore(root).readActive())
    }

    @Test
    fun anEmptyListOfPlansReplacesThePhonesPlans() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        restoreWorkout(root, WorkoutBackup(customPlans = emptyList()))
        assertTrue(CustomPlanStore(root).all().isEmpty())
        assertTrue(CustomPlanRegistry.livePrograms().isEmpty())
    }
}

/** A backup with only Workout's part. */
internal fun workoutFile(backup: WorkoutBackup) = BackupFile(parts = listOf(BackupPart(WorkoutBackupSection, backup)))

/** Workout's part of a backup, if it has one. */
internal fun BackupFile.workout(): WorkoutBackup? = valueOf(WorkoutBackupSection)
