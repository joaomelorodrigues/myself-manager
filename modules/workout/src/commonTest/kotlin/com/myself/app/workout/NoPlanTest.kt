package com.myself.app.workout

import com.myself.app.modules.Modules
import com.myself.app.platform.plusDays
import com.myself.app.platform.readText
import com.myself.app.platform.writeText
import com.myself.app.settings.BackupFile
import com.myself.app.settings.encodeBackup
import com.myself.app.settings.parseBackup
import com.myself.app.settings.workout
import com.myself.app.settings.workoutFile
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * A fresh install has no plan until you make it. Then there is one plan, always the one trained:
 * when workout-active.json names none (or a plan that is gone, or a ready-made one), your plan takes
 * its place. Workouts of the ready-made plans never bring a plan.
 */
private const val MINE = "my-test01"

class NoPlanTest {
    // The app installs its modules as it starts; a test without the app installs this one here.
    init {
        Modules.install(listOf(WorkoutModule))
    }

    private val today = LocalDate(2026, 11, 12)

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

    private fun workout(date: String, planId: String, day: String = "GA") =
        WorkoutSession(date = date, week = 1, day = day, planId = planId, finishedAt = "${date}T19:00:00Z")

    @Test
    fun aFreshInstallHasNoPlanAndKeepsItThatWay() {
        val root = useFakeFileSystem()
        val store = WorkoutStore(root)
        assertNull(store.readActive(today))
        // Workouts saved later (or pulled from the NAS) with the gym plan do not bring it back.
        store.save(workout("2026-11-12", GYM_PLAN_ID))
        assertNull(store.readActive(today))
    }

    /** A plan of yours on the phone: the only kind that can be trained. */
    private fun withPlan(): okio.Path {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        return root
    }

    @Test
    fun withoutAFileYourPlanIsThePlan() {
        val root = withPlan()
        val store = WorkoutStore(root)
        store.save(workout("2026-11-09", MINE, day = "Uaaaaa0"))
        assertEquals(ActivePlan(MINE, today.toString()), store.readActive(today))
        // Saved, so it no longer depends on the workouts.
        assertTrue((root / "workout-active.json").readText().contains(MINE))
        store.replaceAll(emptyList())
        assertEquals(MINE, store.readActive(today)?.planId)
    }

    @Test
    fun workoutsOfTheReadyMadePlansBringNoPlan() {
        // The first workouts were saved before plans had ids, with the gym plan that left the app.
        val root = useFakeFileSystem()
        val store = WorkoutStore(root)
        store.save(WorkoutSession(date = "2026-11-09", week = 1, day = "A", finishedAt = "x"))
        store.save(workout("2026-11-11", "home-strength", day = "FIA"))
        assertNull(store.readActive(today))
    }

    @Test
    fun theLatestWorkoutSaysWhichPlan() {
        val root = withPlan()
        val store = WorkoutStore(root)
        store.save(workout("2026-11-09", "home-strength", day = "FIA"))
        store.save(workout("2026-11-11", MINE, day = "Uaaaaa1"))
        assertEquals(MINE, store.readActive(today)?.planId)
    }

    @Test
    fun aWorkoutOfAPlanThatIsGoneLeavesNoPlan() {
        // No file, workouts of a plan of yours no longer on the phone: no plan, never the gym plan.
        val root = useFakeFileSystem()
        val store = WorkoutStore(root)
        store.save(workout("2026-11-11", "my-lost", day = "Ux"))
        assertNull(store.readActive(today))
    }

    @Test
    fun anActivePlanFileIsKept() {
        val root = withPlan()
        val store = WorkoutStore(root)
        store.writeActive(ActivePlan(MINE, "2026-11-16"))
        // Workouts of another plan do not move it.
        store.save(workout("2026-11-11", GYM_PLAN_ID))
        assertEquals(ActivePlan(MINE, "2026-11-16"), store.readActive(today))
    }

    @Test
    fun aDamagedFileIsReadAsNoFile() {
        val root = withPlan()
        val store = WorkoutStore(root)
        (root / "workout-active.json").writeText("{ not json")
        assertEquals(MINE, store.readActive(today)?.planId)
        // Without a plan of yours, a damaged file is no plan.
        val bare = useFakeFileSystem()
        CustomPlanRegistry.clear()
        (bare / "workout-active.json").writeText("{ not json")
        assertNull(WorkoutStore(bare).readActive(today))
    }

    @Test
    fun clearedYourPlanStaysThePlan() {
        val root = withPlan()
        val store = WorkoutStore(root)
        store.writeActive(ActivePlan(MINE, "2026-11-09"))
        store.writeActive(null)
        // "No plan" is not a choice any more: there is one plan, and it is yours.
        assertEquals(MINE, store.readActive(today)?.planId)
        // Nor does a ready-made plan in the file take its place.
        store.writeActive(ActivePlan(GYM_PLAN_ID, "2026-11-09"))
        assertEquals(MINE, store.readActive(today)?.planId)
    }

    @Test
    fun aBackupWithAPlanRestoresIt() {
        val root = useFakeFileSystem()
        val file = parseBackup(encodeBackup(workoutFile(WorkoutBackup(activePlan = ActivePlan(MINE, "2026-11-16"), customPlans = listOf(samplePlan())))))
        restoreWorkout(root, file.workout()!!)
        assertEquals(ActivePlan(MINE, "2026-11-16"), WorkoutStore(root).readActive(today))
    }

    @Test
    fun aBackupMadeWithNoPlanLeavesNoPlan() {
        val root = useFakeFileSystem()
        WorkoutStore(root).writeActive(ActivePlan(GYM_PLAN_ID, "2026-11-09"))
        // Exported from a phone without a plan: "activePlan": null.
        val text = encodeBackup(workoutFile(WorkoutBackup(workouts = listOf(workout("2026-11-09", GYM_PLAN_ID)))))
        assertTrue(text.contains("\"activePlan\": null"))
        restoreWorkout(root, parseBackup(text).workout()!!)
        assertNull(WorkoutStore(root).readActive(today))
    }

    @Test
    fun aVersion1BackupKeepsThePhonesPlan() {
        val root = withPlan()
        WorkoutStore(root).writeActive(ActivePlan(MINE, "2026-11-09"))
        restoreWorkout(root, parseBackup("""{"version": 1, "workouts": []}""").workout()!!)
        assertEquals(MINE, WorkoutStore(root).readActive(today)?.planId)
    }

    @Test
    fun withoutAPlanThereIsNoWorkoutReminder() {
        val now = LocalDateTime(LocalDate(2026, 11, 16), LocalTime(9, 0))
        assertNull(nextTrainingReminder(null, now, 18, 0))
        // An id the app does not know, or a ready-made plan: no reminder either.
        assertNull(nextTrainingReminder(ActivePlan("plan-x", "2026-11-09"), now, 18, 0))
        withPlan()
        val mine = nextTrainingReminder(ActivePlan(MINE, "2026-11-09"), now, 18, 0)
        assertNotNull(mine)
        assertEquals(LocalDateTime(LocalDate(2026, 11, 16), LocalTime(18, 0)), mine.at)
        assertEquals(MINE, mine.program.id)
    }

    @Test
    fun withoutAPlanTheWeekShowsOnlyWhatWasDone() {
        val monday = LocalDate(2026, 11, 9)
        val strip = weekStrip(monday.plusDays(2), listOf(workout("2026-11-10", GYM_PLAN_ID)), hasPlan = false)
        assertEquals(listOf("no workout", "done", "no workout", "no workout", "no workout", "no workout", "no workout"), strip.map { it.state })
        val cells = trainedCalendar(listOf(workout("2026-11-10", GYM_PLAN_ID), workout("2026-11-10", GYM_PLAN_ID, day = "GB")))
        assertEquals(listOf(LocalDate(2026, 11, 10)), cells.map { it.date })
        assertTrue(cells.all { it.mark == DayMark.DONE })
    }
}
