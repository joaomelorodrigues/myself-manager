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
 * A fresh install has no plan, and nothing picks one for you. Only plans of yours can be trained:
 * phones updated from before keep the plan of yours they trained (from their workouts), backups
 * carry the plan or its absence, and deleting the active plan of yours leaves no plan.
 */
private const val MINE = "meu-teste01"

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

    /** A plan of yours on the phone: the only kind that can be trained. */
    private fun withPlan(): okio.Path {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        return root
    }

    @Test
    fun anUpdatedPhoneWithWorkoutsAndNoFileKeepsThePlanItTrained() {
        val root = withPlan()
        val store = TreinoStore(root)
        store.save(workout("2026-11-09", MINE, day = "Uaaaaa0"))
        assertEquals(ActivePlan(MINE, "2026-11-09"), store.readActive(today))
        // Saved, so it no longer depends on the workouts.
        assertTrue((root / "treino-active.json").readText().contains(MINE))
        store.replaceAll(emptyList())
        assertEquals(MINE, store.readActive(today)?.planId)
    }

    @Test
    fun workoutsOfTheReadyMadePlansBringNoPlan() {
        // The first workouts were saved before plans had ids, with the gym plan that left the app.
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.save(TreinoSession(date = "2026-11-09", week = 1, day = "A", finishedAt = "x"))
        store.save(workout("2026-11-11", "casa-forca", day = "FIA"))
        assertNull(store.readActive(today))
    }

    @Test
    fun theLatestWorkoutSaysWhichPlan() {
        val root = withPlan()
        val store = TreinoStore(root)
        store.save(workout("2026-11-09", "casa-forca", day = "FIA"))
        store.save(workout("2026-11-11", MINE, day = "Uaaaaa1"))
        assertEquals(MINE, store.readActive(today)?.planId)
    }

    @Test
    fun aWorkoutOfAPlanThatIsGoneLeavesNoPlan() {
        // No file, workouts of a plan of yours no longer on the phone: no plan, never the gym plan.
        val root = useFakeFileSystem()
        val store = TreinoStore(root)
        store.save(workout("2026-11-11", "meu-perdido", day = "Ux"))
        assertNull(store.readActive(today))
    }

    @Test
    fun anActivePlanFileIsKept() {
        val root = withPlan()
        val store = TreinoStore(root)
        store.writeActive(ActivePlan(MINE, "2026-11-16"))
        // Workouts of another plan do not move it.
        store.save(workout("2026-11-11", GYM_PLAN_ID))
        assertEquals(ActivePlan(MINE, "2026-11-16"), store.readActive(today))
    }

    @Test
    fun aDamagedFileIsReadAsNoFile() {
        val root = withPlan()
        val store = TreinoStore(root)
        (root / "treino-active.json").writeText("{ não é json")
        assertNull(store.readActive(today))
        (root / "treino-active.json").writeText("{ não é json")
        store.save(workout("2026-11-09", MINE, day = "Uaaaaa0"))
        assertEquals(MINE, store.readActive(today)?.planId)
    }

    @Test
    fun noPlanIsWrittenAndRead() {
        val root = withPlan()
        val store = TreinoStore(root)
        store.writeActive(ActivePlan(MINE, "2026-11-09"))
        store.save(workout("2026-11-09", MINE, day = "Uaaaaa0"))
        store.writeActive(null)
        // Workouts on the phone do not bring the plan back.
        assertNull(store.readActive(today))
    }

    @Test
    fun aBackupWithAPlanRestoresIt() {
        val root = useFakeFileSystem()
        val file = parseBackup(encodeBackup(BackupFile(activePlan = ActivePlan(MINE, "2026-11-16"), customPlans = listOf(samplePlan()))))
        restoreTreino(root, file)
        assertEquals(ActivePlan(MINE, "2026-11-16"), TreinoStore(root).readActive(today))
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
        val root = withPlan()
        TreinoStore(root).writeActive(ActivePlan(MINE, "2026-11-09"))
        restoreTreino(root, parseBackup("""{"version": 1, "treinos": []}"""))
        assertEquals(MINE, TreinoStore(root).readActive(today)?.planId)
    }

    @Test
    fun withoutAPlanThereIsNoWorkoutReminder() {
        val now = LocalDateTime(LocalDate(2026, 11, 16), LocalTime(9, 0))
        assertNull(nextTrainingReminder(null, now, 18, 0))
        // An id the app does not know, or a ready-made plan: no reminder either.
        assertNull(nextTrainingReminder(ActivePlan("plano-x", "2026-11-09"), now, 18, 0))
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
        assertEquals(listOf("sem treino", "feito", "sem treino", "sem treino", "sem treino", "sem treino", "sem treino"), strip.map { it.state })
        val cells = trainedCalendar(listOf(workout("2026-11-10", GYM_PLAN_ID), workout("2026-11-10", GYM_PLAN_ID, day = "GB")))
        assertEquals(listOf(LocalDate(2026, 11, 10)), cells.map { it.date })
        assertTrue(cells.all { it.mark == DayMark.DONE })
    }
}
