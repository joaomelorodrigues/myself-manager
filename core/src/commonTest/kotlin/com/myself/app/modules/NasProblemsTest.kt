package com.myself.app.modules

import com.myself.app.platform.MemoryPrefs
import com.myself.app.store.SyncLogEntry
import com.myself.app.store.presentSyncLog
import com.myself.app.testing.FakeModule
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NasProblemsTest {
    // The app installs its modules as it starts; here, three that have only their ids.
    init {
        Modules.install(listOf(FakeModule("workout"), FakeModule("vitals"), FakeModule("mind")))
    }

    @Test
    fun eachModuleKeepsItsOwnProblemUntilItIsCleared() {
        val prefs = MemoryPrefs()
        val problems = NasProblems(prefs)
        val before = NasProblems.changes.value
        problems.set("workout", "1 workout isn't on the NAS yet: Permission denied")
        assertEquals("1 workout isn't on the NAS yet: Permission denied", NasProblems(prefs).of("workout"))
        assertNull(problems.of("vitals"))
        assertTrue(NasProblems.changes.value > before)
        problems.set("workout", null)
        assertNull(NasProblems(prefs).of("workout"))
    }

    @Test
    fun theConnectionsProblemShowsWhereTheModuleHasNoneOfItsOwn() {
        val problems = NasProblems(MemoryPrefs())
        problems.setConnection("workout", "The NAS can't be reached. Your data stays on the phone.")
        problems.setConnection("vitals", "The NAS can't be reached. Your data stays on the phone.")
        assertEquals("The NAS can't be reached. Your data stays on the phone.", problems.of("workout"))
        assertNull(problems.of("mind"))
        // Its own problem says more, so it comes first.
        problems.set("workout", "1 workout isn't on the NAS yet. The NAS is out of space.")
        assertEquals("1 workout isn't on the NAS yet. The NAS is out of space.", problems.of("workout"))
        // A sign-in that works clears the connection problem of the modules on that account, and only that.
        problems.connectionWorks(listOf("workout", "vitals"))
        assertNull(problems.of("vitals"))
        assertEquals("1 workout isn't on the NAS yet. The NAS is out of space.", problems.of("workout"))
        // Its next NAS action that works clears the rest and says when.
        problems.worked("workout", "2026-12-02T18:00:00+00:00")
        assertNull(problems.of("workout"))
        assertEquals("2026-12-02T18:00:00+00:00", problems.syncedAt("workout"))
        problems.setConnection("mind", "x")
        problems.set("mind", "y")
        problems.clear("mind")
        assertNull(problems.of("mind"))
    }

    @Test
    fun aFailedConnectionSaysWhereToFixItUnlessItIsOnlyOutOfReach() {
        assertEquals(
            "The NAS can't be reached. Your data stays on the phone.",
            connectionProblemLine("Could not reach the NAS at https://nas.example.com:5001. It is only available on home Wi-Fi or while OpenVPN is connected."),
        )
        assertEquals(
            "The NAS asked for the authenticator code. Fix it in its settings, under NAS.",
            connectionProblemLine("Synology needs a one-time code for this account (error 403)."),
        )
    }

    @Test
    fun whatTheNasRefusedIsOnePlainSentence() {
        assertEquals("The NAS is out of space.", nasProblemLine("The NAS is out of disk space or quota (error 415)."))
        assertEquals("The NAS account can't write to this folder.", nasProblemLine("This Synology session does not have permission to upload (error 105)."))
        assertEquals(
            "Its folder on the NAS isn't valid. Check the base folder in its settings, under NAS.",
            nasProblemLine("Synology could not find that folder (error 408). DSM response: {\"code\":408}"),
        )
        assertEquals("A file with that name already exists and was not overwritten.", nasProblemLine("A file with that name already exists and was not overwritten (error 414)."))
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
