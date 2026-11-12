package com.myself.app.treino

import com.myself.app.platform.plusWeeks
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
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
        val program = programById("meu-teste01")
        assertTrue(program.custom)
        assertEquals("Força 2 dias", program.name)
        assertEquals("meu-teste01", findProgram("meu-teste01")?.id)
        assertTrue(CustomPlanRegistry.isLive("meu-teste01"))
        assertEquals("meu-teste01", currentPlanId("meu-teste01"))
        assertEquals(listOf("meu-teste01"), CustomPlanRegistry.livePrograms().map { it.id })
        assertEquals(listOf("meu-teste01"), CustomPlanRegistry.plans.value.map { it.id })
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
        assertEquals(GYM_PLAN_ID, programById("meu-zzzzzzzz").id)
        assertNull(findProgram("meu-zzzzzzzz"))
        assertFalse(programById(GYM_PLAN_ID).custom)
    }

    @Test
    fun aTreinoStoreLoadsThePlansOfItsFolder() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        CustomPlanRegistry.clear()
        assertNull(findProgram("meu-teste01"))
        TreinoStore(root)
        assertEquals("meu-teste01", findProgram("meu-teste01")?.id)
    }

    @Test
    fun anotherFolderOrFileSystemReloads() {
        val first = useFakeFileSystem()
        CustomPlanStore(first).save(samplePlan())
        CustomPlanRegistry.ensureLoaded(first)
        assertNotNull(findProgram("meu-teste01"))
        // A fresh phone (new file system, same path): nothing there.
        val second = useFakeFileSystem()
        CustomPlanRegistry.ensureLoaded(second)
        assertNull(findProgram("meu-teste01"))
    }

    @Test
    fun anActivePlanOfYoursStaysActive() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val store = TreinoStore(root)
        store.writeActive(ActivePlan("meu-teste01", "2026-11-16"))
        val active = store.readActive(today = LocalDate(2027, 1, 4))
        assertEquals(ActivePlan("meu-teste01", "2026-11-16"), active)
        assertEquals(active, migrateActive(active!!, LocalDate(2027, 1, 4)))
    }

    @Test
    fun aDeletedActivePlanLeavesNoPlanNotTheGymPlan() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        CustomPlanStore(root).delete("meu-teste01", keepForHistory = true)
        assertNull(migrateActive(ActivePlan("meu-teste01", "2026-11-16"), LocalDate(2026, 11, 20)))
        // Also when the file still names it (a backup without your plans): no plan, file left alone.
        val store = TreinoStore(root)
        store.writeActive(ActivePlan("meu-teste01", "2026-11-16"))
        assertNull(store.readActive(LocalDate(2026, 11, 20)))
        CustomPlanStore(root).replaceAll(listOf(samplePlan()))
        assertEquals("meu-teste01", store.readActive(LocalDate(2026, 11, 20))?.planId)
    }

    @Test
    fun deletingKeepsThePlanForItsSessionsButLeavesTheList() {
        val root = useFakeFileSystem()
        val store = CustomPlanStore(root)
        store.save(samplePlan())
        store.save(samplePlan("meu-teste02").copy(name = "Outro"))
        store.delete("meu-teste01", keepForHistory = true)
        assertEquals(listOf("meu-teste02"), store.live().map { it.id })
        assertEquals(2, store.all().size)
        assertTrue(store.find("meu-teste01")!!.deleted)
        assertFalse(CustomPlanRegistry.isLive("meu-teste01"))
        assertEquals("Força 2 dias", programById("meu-teste01").name)
        assertEquals(GYM_PLAN_ID, currentPlanId("meu-teste01"))
        assertEquals(listOf("meu-teste02"), CustomPlanRegistry.livePrograms().map { it.id })
        store.delete("meu-teste02", keepForHistory = false)
        assertNull(store.find("meu-teste02"))
        assertNull(findProgram("meu-teste02"))
    }

    @Test
    fun savingAgainReplacesThePlan() {
        val root = useFakeFileSystem()
        val store = CustomPlanStore(root)
        store.save(samplePlan())
        store.save(samplePlan().copy(name = "Novo nome", weeks = 4))
        assertEquals(1, store.all().size)
        assertEquals("Novo nome", programById("meu-teste01").name)
        assertEquals(4, programById("meu-teste01").weeks)
    }

    @Test
    fun theScheduleUsesYourWeekdays() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(samplePlan())
        val program = programById("meu-teste01")
        val start = LocalDate(2026, 11, 16) // a Monday
        assertEquals("Uaaaaa0", slotOn(program, start, start)?.dayId)
        assertNull(slotOn(program, start, LocalDate(2026, 11, 17)))
        assertEquals("Uaaaaa1", slotOn(program, start, LocalDate(2026, 11, 19))?.dayId)
        assertEquals("Uaaaaa2", slotOn(program, start, LocalDate(2026, 11, 21))?.dayId)
        // Eight weeks, then the plan is over.
        assertNull(slotOn(program, start, start.plusWeeks(8)))
        assertEquals(SessionPick(1, "Uaaaaa1", LocalDate(2026, 11, 19)), nextWorkout(program, start, start))
        assertEquals(LocalDate(2026, 11, 26), dateOf(program, start, 2, "Uaaaaa1"))
        // The reminder fires on the next training day.
        val alarm = com.myself.app.notify.nextTrainingAlarm(program, start, LocalDateTime(LocalDate(2026, 11, 17), LocalTime(9, 0)), 18, 0, emptySet())
        assertEquals(LocalDate(2026, 11, 19), alarm?.date)
    }
}
