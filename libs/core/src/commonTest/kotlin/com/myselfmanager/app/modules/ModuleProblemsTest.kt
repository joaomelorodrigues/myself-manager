package com.myselfmanager.app.modules

import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.server.OUT_OF_REACH
import com.myselfmanager.app.store.SyncLogEntry
import com.myselfmanager.app.store.presentSyncLog
import com.myselfmanager.app.testing.FakeModule
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ModuleProblemsTest {
    // The app installs its modules as it starts; here, three that have only their ids.
    init {
        Modules.install(listOf(FakeModule("workout"), FakeModule("vitals"), FakeModule("mind")))
    }

    @Test
    fun eachModuleKeepsItsOwnProblemUntilItIsCleared() {
        val prefs = MemoryPrefs()
        val problems = ModuleProblems(prefs)
        val before = ModuleProblems.changes.value
        problems.set("workout", "The server refused 1 workout.")
        assertEquals("The server refused 1 workout.", ModuleProblems(prefs).of("workout"))
        assertNull(problems.of("vitals"))
        assertTrue(ModuleProblems.changes.value > before)
        problems.set("workout", null)
        assertNull(ModuleProblems(prefs).of("workout"))
    }

    @Test
    fun theConnectionsProblemShowsWhereTheModuleHasNoneOfItsOwn() {
        val problems = ModuleProblems(MemoryPrefs())
        problems.setConnection("workout", OUT_OF_REACH)
        problems.setConnection("vitals", OUT_OF_REACH)
        assertEquals(OUT_OF_REACH, problems.of("workout"))
        assertNull(problems.of("mind"))
        // Its own problem says more, so it comes first.
        problems.set("workout", "The server refused 1 workout.")
        assertEquals("The server refused 1 workout.", problems.of("workout"))
        // A sign-in that works clears the connection problem of the modules on that account, and only that.
        problems.connectionWorks(listOf("workout", "vitals"))
        assertNull(problems.of("vitals"))
        assertEquals("The server refused 1 workout.", problems.of("workout"))
        // Its next sync that works clears the rest and says when.
        problems.worked("workout", "2026-12-02T18:00:00+00:00")
        assertNull(problems.of("workout"))
        assertEquals("2026-12-02T18:00:00+00:00", problems.syncedAt("workout"))
        problems.setConnection("mind", "x")
        problems.set("mind", "y")
        problems.clear("mind")
        assertNull(problems.of("mind"))
    }

    @Test
    fun aLogLineSaysWhichModuleItIsAbout() {
        val rows = presentSyncLog(
            listOf(
                SyncLogEntry("2026-12-02T10:00:00Z", "manual", true, "Workouts uploaded: 2.", module = "Workout"),
                SyncLogEntry("2026-12-02T10:00:00Z", "manual", true, "Sync finished.", module = "Health"),
            ),
            LocalDate(2026, 12, 2),
        )
        assertEquals(listOf("Workout", "Health"), rows.map { it.module })
    }
}
