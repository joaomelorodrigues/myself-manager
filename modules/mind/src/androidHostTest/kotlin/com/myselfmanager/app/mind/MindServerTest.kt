package com.myselfmanager.app.mind

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.ServerAccounts
import com.myselfmanager.app.server.ServerSettings
import com.myselfmanager.app.server.ServerUnreachable
import com.myselfmanager.app.server.ServerWiring
import com.myselfmanager.app.server.SignInProvider
import com.myselfmanager.app.server.Tokens
import com.myselfmanager.app.server.serverSettings
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeServer
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Mind's days on the Myself Manager Server: each goes up once (offline, it waits), and a new phone gets them back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class MindServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, create: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })

    private fun sync() = runBlocking { MindServer.syncNow(app) }

    private fun store() = MindStore(app.filesPath)

    private fun attempt(at: String, score: Double) = MindAttempt("nback", at, score, "N 2", 2)

    @Before
    fun setUp() {
        (app.filesPath / "mind").deleteRecursively()
        (app.filesPath / "server").deleteRecursively()
        server.user("alex", "Alex")
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        app.serverSettings().save(MindModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(MindModule.id, ServerSettings())
        app.moduleProblems().clear(MindModule.id)
    }

    @Test
    fun thePhonesDaysGoUpTheFirstTimeThenEachDayAsItsExercisesAreDone() {
        val notes = PrivateNote("1", "gratitude", "2026-12-13T21:00:00Z", "journal secret")
        store().write(MindFile(attempts = listOf(attempt("2026-12-13T10:00:00Z", 2.0), attempt("2026-12-14T09:00:00Z", 3.0)), notes = listOf(notes)))
        assertEquals("Mind: 2 sent.", sync()?.message)
        val own = server.personal("alex", MindModule.id)
        assertEquals(setOf("day/2026-12-13", "day/2026-12-14"), server.content(own).keys)
        assertTrue("secret" !in server.content(own).toString())

        // Another exercise today: the day goes up again, with both.
        val now = store().read().let { it.copy(attempts = it.attempts + attempt("2026-12-14T18:00:00Z", 4.0)) }
        store().write(now)
        runBlocking { recordMindDay(app, now, LocalDate(2026, 12, 14)) }
        assertTrue(MindServer.hasChanges(app))
        assertEquals("Mind: 1 sent.", sync()?.message)
        assertEquals(2, server.content(own).getValue("day/2026-12-14").jsonObject.getValue("attempts").jsonArray.size)
        assertNull(sync())
    }

    @Test
    fun offlineADayWaitsOnThePhone() {
        sync()
        val day = MindFile(attempts = listOf(attempt("2026-12-14T09:00:00Z", 3.0)))
        store().write(day)
        server.offline = true
        runBlocking { recordMindDay(app, day, LocalDate(2026, 12, 14)) }
        assertThrows(ServerUnreachable::class.java) { sync() }
        server.offline = false
        assertEquals("Mind: 1 sent.", sync()?.message)
    }

    @Test
    fun aPhoneUsedBeforeSigningInGetsTheOtherDaysBack() {
        val own = server.personal("alex", MindModule.id)
        val day = MindDay("2026-12-12", listOf(attempt("2026-12-12T10:00:00Z", 1.0)))
        server.put(own, "alex", EntryChange(ENTRY_DAY, day.date, Json { encodeDefaults = true }.encodeToJsonElement(MindDay.serializer(), day)))
        store().write(MindFile(attempts = listOf(attempt("2026-12-14T10:00:00Z", 3.0))))
        assertEquals("Mind: 1 sent, 1 brought back from the server.", sync()?.message)
        assertEquals(listOf(1.0, 3.0), store().read().attempts.map { it.score })
    }

    @Test
    fun aDayDoneOnTwoPhonesKeepsBoth() {
        val own = server.personal("alex", MindModule.id)
        val json = Json { encodeDefaults = true }
        val morning = attempt("2026-12-14T08:00:00Z", 1.0)
        fun fromTheOtherPhone(vararg attempts: MindAttempt) =
            server.put(own, "alex", EntryChange(ENTRY_DAY, "2026-12-14", json.encodeToJsonElement(MindDay.serializer(), MindDay("2026-12-14", attempts.toList()))))
        fun onTheServer() = server.content(own).getValue("day/2026-12-14").jsonObject.getValue("attempts").jsonArray.size
        fromTheOtherPhone(morning)
        store().write(MindFile(attempts = listOf(attempt("2026-12-14T10:00:00Z", 2.0))))
        // The first sync.
        assertEquals("Mind: 1 sent, 1 brought back from the server.", sync()?.message)
        assertEquals(2, onTheServer())
        // And any other: the other phone does one more, then this one.
        fromTheOtherPhone(*store().read().attempts.toTypedArray(), attempt("2026-12-14T12:00:00Z", 3.0))
        val now = store().update { it.copy(attempts = it.attempts + attempt("2026-12-14T14:00:00Z", 4.0)) }
        runBlocking { recordMindDay(app, now, LocalDate(2026, 12, 14)) }
        sync()
        assertEquals(4, onTheServer())
        assertEquals(4, store().read().attempts.size)
        assertNull(sync())
        // Cut off after the days were put together, with only this phone's still waiting.
        fromTheOtherPhone(*store().read().attempts.toTypedArray(), attempt("2026-12-14T16:00:00Z", 5.0))
        val waiting = store().update { it.copy(attempts = it.attempts + attempt("2026-12-14T18:00:00Z", 6.0)) }
        runBlocking { recordMindDay(app, waiting, LocalDate(2026, 12, 14)) }
        store().update { it.copy(attempts = (it.attempts + attempt("2026-12-14T16:00:00Z", 5.0)).sortedBy(MindAttempt::at)) }
        sync()
        assertEquals(6, onTheServer())
        // Taken by the server with the answer lost, so it still waits, and the other phone did one more.
        runBlocking { recordMindDay(app, store().read(), LocalDate(2026, 12, 14)) }
        fromTheOtherPhone(*store().read().attempts.toTypedArray(), attempt("2026-12-14T20:00:00Z", 7.0))
        sync()
        assertEquals(7, onTheServer())
    }

    @Test
    fun whatOnlyCameFromTheServerIsNotSentBack() {
        val own = server.personal("alex", MindModule.id)
        // Written by a newer app, with a field this one doesn't know.
        server.put(own, "alex", EntryChange(ENTRY_DAY, "2026-12-12", Json.parseToJsonElement("""{"date":"2026-12-12","mood":4,"attempts":[{"exercise":"nback","at":"2026-12-12T10:00:00Z","score":1.0,"detail":"N 2","level":2}]}""")))
        assertEquals("Mind: 1 brought back from the server.", sync()?.message)
        assertTrue("mood" in server.content(own).getValue("day/2026-12-12").toString())
    }

    @Test
    fun aPhoneWithNoneGetsItsDaysBack() {
        val own = server.personal("alex", MindModule.id)
        val json = Json { encodeDefaults = true }
        listOf("2026-12-12" to 1.0, "2026-12-13" to 2.0).forEach { (day, score) ->
            val data = json.encodeToJsonElement(MindDay.serializer(), MindDay(day, listOf(attempt("${day}T10:00:00Z", score))))
            server.put(own, "alex", EntryChange(ENTRY_DAY, day, data))
        }
        assertEquals("Mind: 2 brought back from the server.", sync()?.message)
        assertEquals(listOf(1.0, 2.0), store().read().attempts.map { it.score })
        // Not empty any more: nothing more to bring back.
        assertNull(sync())
    }
}
