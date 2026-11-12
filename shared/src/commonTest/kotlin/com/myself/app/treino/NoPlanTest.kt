package com.myself.app.treino

import com.myself.app.notify.nextTrainingReminder
import com.myself.app.platform.plusDays
import com.myself.app.platform.readText
import com.myself.app.platform.writeText
import com.myself.app.settings.BackupFile
import com.myself.app.settings.encodeBackup
import com.myself.app.settings.parseBackup
import com.myself.app.settings.restoreTreino
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A fresh install has no plan, and nothing picks one for you. Phones updated from before keep the
 * plan they trained (from their workouts), backups carry the plan or its absence, and deleting the
 * active plan of yours leaves no plan.
 */
class NoPlanTest {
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
        TreinoSession(date = date, week = 1, day = day, planId = planId, finishedAt = "${date}T19:00:00Z")

    @Test
    fun aFreshInstallHasNoPlanAndKeepsItThatWay() {
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        assertNull(store.readActive(today))
        // The choice is written down: workouts saved later (or pulled from the NAS) do not bring a plan.
        assertTrue((root / "treino-active.json").readText().contains("\"planId\":\"\""))
        store.save(workout("2026-11-12", GYM_PLAN_ID))
        assertNull(store.readActive(today))
    }

    @Test
    fun anUpdatedPhoneWithWorkoutsAndNoFileKeepsThePlanItTrained() {
        // The first workouts were saved before plans had ids: the gym plan, from 9 November, as before.
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.save(TreinoSession(date = "2026-11-09", week = 1, day = "A", finishedAt = "x"))
        assertEquals(ActivePlan(GYM_PLAN_ID, "2026-11-09"), store.readActive(today))
        // Saved, so it no longer depends on the workouts.
        assertTrue((root / "treino-active.json").readText().contains(GYM_PLAN_ID))
        store.replaceAll(emptyList())
        assertEquals(GYM_PLAN_ID, store.readActive(today)?.planId)
    }

    @Test
    fun theLatestWorkoutSaysWhichPlan() {
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.save(workout("2026-11-09", GYM_PLAN_ID))
        store.save(workout("2026-11-11", "casa-forca", day = "FIA"))
        // A retired home plan: today's home plan.
        assertEquals(HOME_PLAN_ID, store.readActive(today)?.planId)
    }

    @Test
    fun aWorkoutOfAPlanOfYoursKeepsThatPlan() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val store = TreinoStore(root)
        store.save(workout("2026-11-11", "meu-teste01", day = "Uaaaaa0"))
        assertEquals("meu-teste01", store.readActive(today)?.planId)
    }

    @Test
    fun aWorkoutOfAPlanThatIsGoneFallsToTheOldDefault() {
        // No file, workouts of a plan of yours no longer on the phone: the gym plan, as before.
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.save(workout("2026-11-11", "meu-perdido", day = "Ux"))
        assertEquals(GYM_PLAN_ID, store.readActive(today)?.planId)
    }

    @Test
    fun anActivePlanFileIsKept() {
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.writeActive(ActivePlan(HOME_PLAN_ID, "2026-11-16"))
        // Workouts of another plan do not move it.
        store.save(workout("2026-11-11", GYM_PLAN_ID))
        assertEquals(ActivePlan(HOME_PLAN_ID, "2026-11-16"), store.readActive(today))
    }

    @Test
    fun aDamagedFileIsReadAsNoFile() {
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        (root / "treino-active.json").writeText("{ não é json")
        assertNull(store.readActive(today))
        (root / "treino-active.json").writeText("{ não é json")
        store.save(workout("2026-11-09", GYM_PLAN_ID))
        assertEquals(GYM_PLAN_ID, store.readActive(today)?.planId)
    }

    @Test
    fun noPlanIsWrittenAndRead() {
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.writeActive(ActivePlan(GYM_PLAN_ID, "2026-11-09"))
        store.save(workout("2026-11-09", GYM_PLAN_ID))
        store.writeActive(null)
        // Workouts on the phone do not bring the plan back.
        assertNull(store.readActive(today))
    }

    @Test
    fun aBackupWithAPlanRestoresIt() {
        val root = useFakeFileSystem()
        val file = parseBackup(encodeBackup(BackupFile(activePlan = ActivePlan(HOME_PLAN_ID, "2026-11-16"))))
        restoreTreino(root, file)
        assertEquals(ActivePlan(HOME_PLAN_ID, "2026-11-16"), TreinoStore(root).readActive(today))
    }

    @Test
    fun aBackupMadeWithNoPlanLeavesNoPlan() {
        val root = useFakeFileSystem()
        TreinoStore(root).writeActive(ActivePlan(GYM_PLAN_ID, "2026-11-09"))
        // Exported from a phone without a plan: "activePlan": null.
        val text = encodeBackup(BackupFile(treinos = listOf(workout("2026-11-09", GYM_PLAN_ID))))
        assertTrue(text.contains("\"activePlan\": null"))
        restoreTreino(root, parseBackup(text))
        assertNull(TreinoStore(root).readActive(today))
    }

    @Test
    fun aVersion1BackupKeepsThePhonesPlan() {
        val root = useFakeFileSystem()
        TreinoStore(root).writeActive(ActivePlan(HOME_PLAN_ID, "2026-11-09"))
        restoreTreino(root, parseBackup("""{"version": 1, "treinos": []}"""))
        assertEquals(HOME_PLAN_ID, TreinoStore(root).readActive(today)?.planId)
    }

    @Test
    fun withoutAPlanThereIsNoWorkoutReminder() {
        val now = LocalDateTime(LocalDate(2026, 11, 16), LocalTime(9, 0))
        assertNull(nextTrainingReminder(null, now, 18, 0))
        // An id the app does not know: no reminder either, not one for the gym plan.
        assertNull(nextTrainingReminder(ActivePlan("plano-x", "2026-11-09"), now, 18, 0))
        val gym = nextTrainingReminder(ActivePlan(GYM_PLAN_ID, "2026-11-09"), now, 18, 0)
        assertNotNull(gym)
        assertEquals(LocalDateTime(LocalDate(2026, 11, 16), LocalTime(18, 0)), gym.at)
        assertEquals(GYM_PLAN_ID, gym.program.id)
    }

    @Test
    fun withoutAPlanTheWeekShowsOnlyWhatWasDone() {
        val monday = LocalDate(2026, 11, 9)
        val strip = weekStrip(null, monday, monday.plusDays(2), listOf(workout("2026-11-10", GYM_PLAN_ID)))
        assertEquals(listOf("descanso", "feito", "descanso", "descanso", "descanso", "descanso", "descanso"), strip.map { it.state })
        val cells = trainedCalendar(listOf(workout("2026-11-10", GYM_PLAN_ID), workout("2026-11-10", GYM_PLAN_ID, day = "GB")))
        assertEquals(listOf(LocalDate(2026, 11, 10)), cells.map { it.date })
        assertTrue(cells.all { it.mark == DayMark.DONE })
    }
}
