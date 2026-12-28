package com.myself.app.vitals

import androidx.test.core.app.ApplicationProvider
import com.myself.app.export.LisbonTime
import com.myself.app.export.encode
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthStoreStatus
import com.myself.app.health.healthGateway
import com.myself.app.modules.moduleProblems
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.delete
import com.myself.app.platform.deleteRecursively
import com.myself.app.platform.filesPath
import com.myself.app.platform.minusDays
import com.myself.app.platform.readText
import com.myself.app.server.ServerAccounts
import com.myself.app.server.ServerSettings
import com.myself.app.server.ServerWiring
import com.myself.app.server.SignInProvider
import com.myself.app.server.Tokens
import com.myself.app.server.serverSettings
import com.myself.app.sharelink.AuthConfig
import com.myself.app.sharelink.EntryChange
import com.myself.app.store.LocalHealthStore
import com.myself.app.testing.FAKE_SERVER_URL
import com.myself.app.testing.FakeHealth
import com.myself.app.testing.FakeServer
import com.myself.app.testing.stepDay
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Clock
import kotlin.time.Instant

/** Health on the Myself Server: the phone's days go up, the food an assistant logged comes down, and the page reads the days the phone doesn't have. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class HealthServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig) = Tokens("alex", "refresh", null, 300)
        override suspend fun refresh(config: AuthConfig, refreshToken: String) = Tokens("alex", "refresh", null, 300)
        override suspend fun signOut(config: AuthConfig, refreshToken: String) {}
    }, http = { _ -> server.http() })
    private val health = FakeHealth()
    private val today = LisbonTime.today()

    private fun sync() = runBlocking { HealthServer.sync(app, "manual", null) }

    private fun load(vararg dates: LocalDate) = runBlocking { loadVitals(app, dates.toList()) }

    private fun food(kcal: Int, protein: Int) = Json.parseToJsonElement(
        """{"meals":[{"meal":"lunch","time":"13:00","description":"Soup","totals":{"kcal":$kcal}}],"day_totals":{"kcal":$kcal,"protein_g":$protein}}""",
    )

    @Before
    fun setUp() {
        listOf("vitals-cache", "server", "health-queue").forEach { (app.filesPath / it).deleteRecursively() }
        (app.filesPath / "upload-ledger.json").delete()
        server.user("alex", "Alex")
        HealthServer.gateway = { health }
        ServerWiring.http = { _ -> server.http() }
        ServerWiring.accounts = { accounts }
        ServerWiring.syncAfterSaves = false
        app.serverSettings().save(VitalsModule.id, ServerSettings(FAKE_SERVER_URL))
        runBlocking { accounts.signIn(FAKE_SERVER_URL) }
    }

    @After
    fun tearDown() {
        HealthServer.gateway = ::healthGateway
        ServerWiring.reset()
        app.serverSettings().save(VitalsModule.id, ServerSettings())
        app.moduleProblems().clear(VitalsModule.id)
    }

    @Test
    fun theDaysGoUpAndTheFoodLoggedComesDown() {
        val own = server.personal("alex", VitalsModule.id)
        server.put(own, "assistant", EntryChange(ENTRY_FOOD, today.toString(), food(600, 40)))

        assertEquals("Health: 2 sent, food for 1 day from the server. Read 2 days: ${today.minusDays(1)}, $today.", sync()?.message)
        assertEquals(setOf("day/${today.minusDays(1)}", "day/$today", "food/$today"), server.content(own).keys)
        assertEquals(600, load(today).days.single().food.kcal)

        // Changed since: only what changed comes down.
        server.put(own, "assistant", EntryChange(ENTRY_FOOD, today.toString(), food(900, 55)))
        assertTrue(sync()!!.message.contains("food for 1 day from the server"))
        assertEquals(900, load(today).days.single().food.kcal)
    }

    @Test
    fun thePageReadsFromTheServerTheDaysThePhoneDoesntHave() {
        HealthServer.gateway = { object : HealthGateway by health {
            override fun status() = HealthStoreStatus.NOT_INSTALLED
            override fun isAvailable() = false
        } }
        val old = LocalDate.parse("2025-03-01")
        val own = server.personal("alex", VitalsModule.id)
        server.put(own, "alex", EntryChange(ENTRY_DAY, old.toString(), Json.parseToJsonElement(stepDay(old).encode())))

        val loaded = load(old, old.minusDays(1))
        assertEquals(12L, loaded.days.first().activity.steps)
        assertNull(loaded.note)
        // Kept: the next look doesn't ask again.
        server.offline = true
        assertEquals(12L, load(old).days.single().activity.steps)
    }

    @Test
    fun aDayThatMayStillChangeIsReadAgain() {
        var steps = 2_000L
        HealthServer.gateway = { object : HealthGateway by health {
            override suspend fun readDay(date: LocalDate, exportedAt: Instant, activeTypes: Set<String>?) = health.readDay(date, exportedAt, activeTypes)
                .let { it.copy(exportedAt = LisbonTime.format(Clock.System.now()), summary = it.summary.copy(steps = steps)) }
        } }
        val old = today.minusDays(5)
        load(old, today)
        steps = 9_000L
        assertEquals(listOf(2_000L, 9_000L), load(old, today).days.map { it.activity.steps })
    }

    @Test
    fun anUnreadableDayLeftOnThePhoneIsKept() {
        val old = LocalDate.parse("2025-03-01")
        val store = LocalHealthStore(app.filesPath)
        val file = store.writeDay(old, """{"date":"2025-03""")
        store.markPending(old, "2025-03-02T10:00:00+00:00", null)
        val queue = HealthServer.records.queue(app)
        runBlocking { queueLeftovers(store, queue, "2026-12-28T10:00:00+00:00") }
        assertEquals("""{"date":"2025-03""", (file.parent!! / "${file.name}.unreadable").readText())
        assertNull(store.existingFile(old))
        assertEquals(0, runBlocking { queue.size() })
    }

    @Test
    fun withNoOneSignedInNothingIsReadAndThePageSaysWhy() {
        app.serverSettings().save(VitalsModule.id, ServerSettings())
        assertNull(sync())
        assertTrue(health.reads.isEmpty())
        assertEquals("Sign in to the server in Health's settings to read the history.", load(LocalDate.parse("2025-03-01")).note)
    }
}
