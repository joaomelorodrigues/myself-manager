package com.myself.app.mind

import androidx.test.core.app.ApplicationProvider
import com.myself.app.migration.NasToServer
import com.myself.app.modules.nasProblems
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.deleteRecursively
import com.myself.app.platform.filesPath
import com.myself.app.server.ServerAccounts
import com.myself.app.server.ServerSettings
import com.myself.app.server.ServerUnreachable
import com.myself.app.server.ServerWiring
import com.myself.app.server.SignInProvider
import com.myself.app.server.Tokens
import com.myself.app.server.serverSettings
import com.myself.app.sharelink.AuthConfig
import com.myself.app.sharelink.EntryChange
import com.myself.app.testing.FAKE_SERVER_URL
import com.myself.app.testing.FakeServer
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

/** Mind's days on the Myself Server: each goes up once (off the VPN, it waits), and a new phone gets them back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class MindServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String, trustSelfSigned: Boolean) {}
    }, http = { _, _ -> server.http() })

    private fun sync() = runBlocking { MindServer.syncNow(app) }

    private fun store() = MindStore(app.filesPath)

    private fun attempt(at: String, score: Double) = MindAttempt("nback", at, score, "N 2", 2)

    @Before
    fun setUp() {
        (app.filesPath / "mind").deleteRecursively()
        (app.filesPath / "server").deleteRecursively()
        server.user("alex", "Alex")
        ServerWiring.http = { _, _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        NasToServer.skip(app, MindModule.id)
        app.serverSettings().save(MindModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL, false) }
    }

    @After
    fun tearDown() {
        ServerWiring.reset()
        app.serverSettings().save(MindModule.id, ServerSettings())
        app.nasProblems().clear(MindModule.id)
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
    fun offTheVpnADayWaitsOnThePhone() {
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
