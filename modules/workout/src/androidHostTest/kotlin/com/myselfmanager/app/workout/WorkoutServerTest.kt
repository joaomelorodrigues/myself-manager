package com.myselfmanager.app.workout

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.ServerAccounts
import com.myselfmanager.app.server.ServerSettings
import com.myselfmanager.app.server.ServerWiring
import com.myselfmanager.app.server.SignInProvider
import com.myselfmanager.app.server.Tokens
import com.myselfmanager.app.server.serverSettings
import com.myselfmanager.app.settings.BackupFile
import com.myselfmanager.app.settings.BackupPart
import com.myselfmanager.app.settings.encodeBackup
import com.myselfmanager.app.settings.importBackup
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Workout's sessions on the Myself Manager Server: the finished ones go up once (from the phone or the watch), and come back to a phone with none. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class WorkoutServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, create: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })

    private fun sync() = runBlocking { WorkoutServer.syncNow(app) }

    private fun store() = WorkoutStore(app.filesPath)

    private fun session(date: String, day: String, finished: Boolean = true, uploaded: Boolean = false) = WorkoutSession(
        date = date,
        week = 1,
        day = day,
        startedAt = "${date}T08:00:00+00:00",
        finishedAt = if (finished) "${date}T08:45:00+00:00" else null,
        durationMinutes = if (finished) 45 else null,
        uploaded = uploaded,
        planId = "mine",
        planName = "My plan",
    )

    @Before
    fun setUp() {
        (app.filesPath / "workouts").deleteRecursively()
        (app.filesPath / "server").deleteRecursively()
        server.user("alex", "Alex")
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        app.serverSettings().save(WorkoutModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(WorkoutModule.id, ServerSettings())
        app.moduleProblems().clear(WorkoutModule.id)
    }

    @Test
    fun theFinishedSessionsGoUpOnceAndAWorkoutUnderWayStaysOnThePhone() {
        // One sent before, one never sent, one under way.
        store().save(session("2026-12-10", "A", uploaded = true))
        store().save(session("2026-12-12", "B"))
        store().save(session("2026-12-14", "A", finished = false))
        assertEquals("Workout: 2 sent.", sync()?.message)
        val own = server.personal("alex", WorkoutModule.id)
        assertEquals(setOf("session/2026-12-10_A", "session/2026-12-12_B"), server.content(own).keys)
        val sent = server.content(own).getValue("session/2026-12-12_B").jsonObject
        assertEquals(JsonPrimitive(45), sent["durationMinutes"])
        assertFalse("uploaded" in sent)
        assertTrue(store().pending().isEmpty())
        assertNull(sync())
    }

    @Test
    fun aWorkoutFromTheWatchGoesUpWithTheNextSync() {
        sync()
        // Saved by the watch's service, not yet handed over.
        store().save(session("2026-12-14", "A"))
        assertEquals("Workout: 1 sent.", sync()?.message)
        assertTrue(store().find("2026-12-14", "A")!!.uploaded)
        assertTrue("session/2026-12-14_A" in server.content(server.personal("alex", WorkoutModule.id)))
    }

    @Test
    fun aPhoneUsedBeforeSigningInGetsTheOthersBack() {
        val own = server.personal("alex", WorkoutModule.id)
        listOf(session("2026-12-10", "A"), session("2026-12-14", "A")).forEach { server.put(own, "alex", it.entry()) }
        store().save(session("2026-12-12", "B"))
        store().save(session("2026-12-14", "A", finished = false))
        assertEquals("Workout: 1 sent, 1 brought back from the server.", sync()?.message)
        assertEquals(listOf("2026-12-14", "2026-12-12", "2026-12-10"), store().list().map { it.date })
        // The one under way stays under way.
        assertEquals(null, store().find("2026-12-14", "A")!!.finishedAt)
        assertNull(sync())
        // Cancelled: the finished one comes with the next send.
        store().discard(store().find("2026-12-14", "A")!!)
        store().save(session("2026-12-15", "B"))
        assertEquals("Workout: 1 sent, 1 brought back from the server.", sync()?.message)
        assertTrue(store().find("2026-12-14", "A")!!.finishedAt != null)
    }

    @Test
    fun whatAnotherPhoneChangedIsNotPutBackAsItWas() {
        store().save(session("2026-12-10", "A"))
        sync()
        val own = server.personal("alex", WorkoutModule.id)
        server.put(own, "alex", session("2026-12-10", "A").copy(notes = "Edited on the other phone").entry())
        store().save(session("2026-12-12", "B"))
        sync()
        assertTrue("Edited" in server.content(own).getValue("session/2026-12-10_A").toString())
    }

    @Test
    fun aBackupImportedAfterTheFirstSyncGoesUpToo() {
        // Signed in first, with nothing on the phone but what was done since.
        store().save(session("2026-12-12", "B"))
        sync()
        // Sent once before, to another server: the backup says so.
        val sections = listOf(WorkoutBackupSection)
        val old = WorkoutBackup(workouts = listOf(session("2026-12-10", "A", uploaded = true), session("2026-12-12", "B", uploaded = true)))
        importBackup(app, encodeBackup(BackupFile(parts = listOf(BackupPart(WorkoutBackupSection, old)))), sections)
        assertEquals("Workout: 1 sent.", sync()?.message)
        assertEquals(setOf("session/2026-12-10_A", "session/2026-12-12_B"), server.content(server.personal("alex", WorkoutModule.id)).keys)
        assertNull(sync())
    }

    @Test
    fun aSessionTheAssistantLoggedComesDownOnTheNextSync() {
        store().save(session("2026-12-10", "A"))
        sync()
        val own = server.personal("alex", WorkoutModule.id)
        server.put(own, "assistant", session("2026-12-14", "home").entry())
        assertEquals("Workout: 1 brought back from the server.", sync()?.message)
        assertEquals("home", store().find("2026-12-14", "home")!!.day)
        assertTrue(store().find("2026-12-14", "home")!!.uploaded)
        assertNull(sync())
    }

    @Test
    fun aPhoneWithNoneGetsItsSessionsBack() {
        val own = server.personal("alex", WorkoutModule.id)
        listOf(session("2026-12-10", "A"), session("2026-12-12", "B")).forEach { server.put(own, "alex", it.entry()) }
        server.put(own, "alex", EntryChange(ENTRY_SESSION, "broken", JsonPrimitive("not a session")))
        // The one it can't read is left out.
        assertEquals("Workout: 2 brought back from the server.", sync()?.message)
        val back = store().list()
        assertEquals(listOf("2026-12-12", "2026-12-10"), back.map { it.date })
        assertTrue(back.all { it.uploaded })
        // Not empty any more, and nothing to send: nothing to say.
        assertNull(sync())
    }
}
