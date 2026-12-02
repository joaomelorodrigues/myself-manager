package com.myself.app.sync

import androidx.test.core.app.ApplicationProvider
import com.myself.app.modules.ModuleNas
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.modulesOn
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.store.LocalHealthStore
import com.myself.app.vitals.HealthNas
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutNas
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A sync is each module's part: a module that is off has none, and a run that no module logged
 * (Health off) still writes its line, so "Sync now" shows what happened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class ModuleSyncTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        app.moduleSwitches().set(VitalsModule.id, on = true)
    }

    private fun part(module: String = "Workout", outcome: () -> SyncOutcome?) = SyncPart(
        module,
        object : ModuleNas {
            override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?) = outcome()
        },
    )

    @Test
    fun healthTurnedOffHasNoPartInASync() {
        assertTrue(HealthNas in app.modulesOn().mapNotNull { it.nas })
        app.moduleSwitches().set(VitalsModule.id, on = false)
        val parts = app.modulesOn().mapNotNull { it.nas }
        assertFalse(HealthNas in parts)
        assertTrue(WorkoutNas in parts)
    }

    @Test
    fun eachPartNoModuleLoggedHasItsOwnLineNamedAfterItsModule() = runBlocking {
        val store = LocalHealthStore(app.filesPath)
        val outcome = SyncRunner(
            app,
            parts = {
                listOf(
                    part("Workout") { SyncOutcome(true, false, "Workouts uploaded: 2.") },
                    part("Mind") { null },
                )
            },
        ).run("manual", null)
        assertTrue(outcome.success)
        assertEquals("Workouts uploaded: 2.", store.log().first().message)
        assertEquals("Workout", store.log().first().module)
        assertEquals(null, store.snapshot().lastError)
    }

    @Test
    fun aModulesFailureIsItsLineNotTheConnectionsError() = runBlocking {
        val store = LocalHealthStore(app.filesPath)
        val failed = SyncRunner(app, parts = { listOf(part { throw IllegalStateException("Permission denied") }) }).run("manual", null)
        assertFalse(failed.success)
        assertFalse(store.log().first().success)
        assertEquals("Workout", store.log().first().module)
        assertEquals(null, store.snapshot().lastError)
    }

    @Test
    fun aRunWithNothingToDoSaysSo() = runBlocking {
        val store = LocalHealthStore(app.filesPath)
        SyncRunner(app, parts = { listOf(part { null }) }).run("manual", null)
        assertEquals(NOTHING_TO_SYNC, store.log().first().message)
        assertEquals(null, store.log().first().module)
    }

    @Test
    fun aLoggedPartIsNotLoggedTwice() = runBlocking {
        val store = LocalHealthStore(app.filesPath)
        val before = store.log().size
        SyncRunner(app, parts = { listOf(part { SyncOutcome(true, false, "Nothing to upload.", logged = true) }) }).run("manual", null)
        assertEquals(before, store.log().size)
    }
}
