package com.myselfmanager.app.workout

import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CustomPlanRegistryTest {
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

    @Test
    fun aSavedPlanIsFoundByIdWithoutAContext() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val program = programById("my-test01")
        assertTrue(program.custom)
        assertEquals("Strength 2 days", program.name)
        assertEquals("my-test01", findProgram("my-test01")?.id)
        assertTrue(CustomPlanRegistry.isLive("my-test01"))
        assertEquals("my-test01", currentPlanId("my-test01"))
        assertEquals(listOf("my-test01"), CustomPlanRegistry.livePrograms().map { it.id })
        assertEquals(listOf("my-test01"), CustomPlanRegistry.plans.value.map { it.id })
    }

    @Test
    fun theLibraryAndUnknownIdsWorkAsBefore() {
        useFakeFileSystem()
        assertEquals(GYM_PLAN_ID, programById(GYM_PLAN_ID).id)
        assertEquals(HOME_PLAN_ID, programById(HOME_PLAN_ID).id)
        assertEquals("upper-lower", programById("upper-lower").id)
        assertEquals(GYM_PLAN_ID, programById("nao-existe").id)
        assertEquals(HOME_PLAN_ID, programById("casa-velho").id)
        // A plan of yours the phone does not have falls back like any unknown id.
        assertEquals(GYM_PLAN_ID, programById("my-zzzzzzzz").id)
        assertNull(findProgram("my-zzzzzzzz"))
        assertFalse(programById(GYM_PLAN_ID).custom)
    }

    @Test
    fun aWorkoutStoreLoadsThePlansOfItsFolder() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        CustomPlanRegistry.clear()
        assertNull(findProgram("my-test01"))
        WorkoutStore(root)
        assertEquals("my-test01", findProgram("my-test01")?.id)
    }

    @Test
    fun anotherFolderOrFileSystemReloads() {
        val first = useFakeFileSystem()
        CustomPlanStore(first).save(samplePlan())
        CustomPlanRegistry.ensureLoaded(first)
        assertNotNull(findProgram("my-test01"))
        // A fresh phone (new file system, same path): nothing there.
        val second = useFakeFileSystem()
        CustomPlanRegistry.ensureLoaded(second)
        assertNull(findProgram("my-test01"))
    }

    @Test
    fun anActivePlanOfYoursStaysActive() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val store = WorkoutStore(root)
        store.writeActive(ActivePlan("my-test01", "2026-11-16"))
        val active = store.readActive(today = LocalDate(2027, 1, 4))
        assertEquals(ActivePlan("my-test01", "2026-11-16"), active)
        assertEquals(active, migrateActive(active!!, LocalDate(2027, 1, 4)))
    }

    @Test
    fun aDeletedActivePlanLeavesNoPlanNotTheGymPlan() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        CustomPlanStore(root).delete("my-test01", keepForHistory = true)
        assertNull(migrateActive(ActivePlan("my-test01", "2026-11-16"), LocalDate(2026, 11, 20)))
        // Also when the file still names it (a backup without your plans): no plan, file left alone.
        val store = WorkoutStore(root)
        store.writeActive(ActivePlan("my-test01", "2026-11-16"))
        assertNull(store.readActive(LocalDate(2026, 11, 20)))
        CustomPlanStore(root).replaceAll(listOf(samplePlan()))
        assertEquals("my-test01", store.readActive(LocalDate(2026, 11, 20))?.planId)
    }

    @Test
    fun deletingKeepsThePlanForItsSessionsButLeavesTheList() {
        val root = useFakeFileSystem()
        val store = CustomPlanStore(root)
        store.save(samplePlan())
        store.save(samplePlan("my-test02").copy(name = "Other"))
        store.delete("my-test01", keepForHistory = true)
        assertEquals(listOf("my-test02"), store.live().map { it.id })
        assertEquals(2, store.all().size)
        assertTrue(store.find("my-test01")!!.deleted)
        assertFalse(CustomPlanRegistry.isLive("my-test01"))
        assertEquals("Strength 2 days", programById("my-test01").name)
        assertEquals(GYM_PLAN_ID, currentPlanId("my-test01"))
        assertEquals(listOf("my-test02"), CustomPlanRegistry.livePrograms().map { it.id })
        store.delete("my-test02", keepForHistory = false)
        assertNull(store.find("my-test02"))
        assertNull(findProgram("my-test02"))
    }

    @Test
    fun savingAgainReplacesThePlan() {
        val root = useFakeFileSystem()
        val store = CustomPlanStore(root)
        store.save(samplePlan())
        store.save(samplePlan().copy(name = "Novo nome", weeks = 4))
        assertEquals(1, store.all().size)
        assertEquals("Novo nome", programById("my-test01").name)
        assertEquals(ENDLESS_WEEKS, programById("my-test01").weeks)
    }
}
