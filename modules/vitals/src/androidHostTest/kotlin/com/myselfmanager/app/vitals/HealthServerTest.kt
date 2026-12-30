package com.myselfmanager.app.vitals

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.HealthDayInputs
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.export.ReadErrorJson
import com.myselfmanager.app.export.buildHealthDay
import com.myselfmanager.app.export.encode
import com.myselfmanager.app.health.HealthGateway
import com.myselfmanager.app.health.HealthStoreStatus
import com.myselfmanager.app.health.healthGateway
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.server.ServerAccounts
import com.myselfmanager.app.server.ServerSettings
import com.myselfmanager.app.server.ServerWiring
import com.myselfmanager.app.server.SignInProvider
import com.myselfmanager.app.server.Tokens
import com.myselfmanager.app.server.serverSettings
import com.myselfmanager.app.sharelink.AuthConfig
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.testing.FAKE_SERVER_URL
import com.myselfmanager.app.testing.FakeHealth
import com.myselfmanager.app.testing.FakeServer
import com.myselfmanager.app.testing.stepDay
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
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
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.settings.UserProfile
import com.myselfmanager.app.settings.ProfileStore

/** Health on the Myself Manager Server: the phone's days go up, the food an assistant logged comes down, and the page reads the days the phone doesn't have. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class HealthServerTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val server = FakeServer()
    private val accounts = ServerAccounts(MemoryPrefs(), object : SignInProvider {
        override suspend fun signIn(config: AuthConfig, create: Boolean) = Tokens("alex", "refresh", null, 300)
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
        HealthConsent.set(app, true)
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
    fun nothingGoesUpWithoutAYesForThisServerAndAccount() {
        HealthConsent.set(app, false)
        assertNull(sync())
        assertTrue(server.requests.none { it.endsWith("/entries") })
        assertNull(app.moduleProblems().of(VitalsModule.id))

        // A yes for one account isn't one for the next.
        HealthConsent.set(app, true)
        assertTrue(HealthConsent.given(app))
        runBlocking { accounts.signOut(FAKE_SERVER_URL) }
        assertTrue(!HealthConsent.given(app))
    }

    @Test
    fun theMeasurementsGoUpOnlyWithAYesAndComeToANewPhone() {
        val profiles = ProfileStore(app.filesPath)
        val mine = UserProfile("Alex", "M", "1990-01-01", "180", "80", "Stay fit", onboarded = true)
        val own = server.personal("alex", VitalsModule.id)
        app.preferences("health_about_you").edit().clear().commit()
        try {
            HealthConsent.set(app, false)
            profiles.write(mine)
            sync()
            assertTrue("profile/me" !in server.content(own))

            HealthConsent.set(app, true)
            sync()
            assertTrue("profile/me" in server.content(own))

            // Another phone: nothing here, no yes given yet. The name is this phone's.
            HealthConsent.set(app, false)
            app.preferences("health_about_you").edit().clear().commit()
            profiles.write(UserProfile("Lee", onboarded = true))
            sync()
            assertEquals(mine.copy(name = "Lee"), profiles.read())

            // Changed here since: it goes up, and isn't undone.
            HealthConsent.set(app, true)
            profiles.write(mine.copy(weightKg = "82"))
            sync()
            assertEquals("82", profiles.read().weightKg)
            assertTrue("82" in server.content(own).getValue("profile/me").toString())
        } finally {
            profiles.write(UserProfile())
        }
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

    /** Health Connect as it answers now: the steps of each day (none: nothing), and the types that fail. */
    private var steps: Long? = 9_000L
    private var failing = emptySet<String>()
    private var reads = 0

    private fun changingHealth() {
        HealthServer.gateway = { object : HealthGateway by health {
            override suspend fun readDay(date: LocalDate, exportedAt: Instant, activeTypes: Set<String>?): HealthDayDocument {
                reads++
                val day = steps?.let { count -> stepDay(date).let { it.copy(summary = it.summary.copy(steps = count)) } }
                    ?: buildHealthDay(date, exportedAt, HealthDayInputs())
                return day.copy(exportedAt = LisbonTime.format(Clock.System.now()), readErrors = failing.map { ReadErrorJson(it, "Rate limited") })
            }
        } }
    }

    @Test
    fun aDayReadInPartNeverReplacesAWholeOne() {
        changingHealth()
        assertEquals(9_000L, load(today).days.single().activity.steps)
        steps = 1L
        failing = setOf("heartRate")
        assertEquals(9_000L, load(today).days.single().activity.steps)
        // A type never allowed fails every time: the day still moves on.
        listOf("vitals-cache").forEach { (app.filesPath / it).deleteRecursively() }
        load(today)
        steps = 5_000L
        assertEquals(5_000L, load(today).days.single().activity.steps)
    }

    @Test
    fun anOldDayReadInPartIsReadAgainOnceTheRestCanBe() {
        changingHealth()
        val old = today.minusDays(5)
        failing = setOf("heartRate")
        load(old, today)
        reads = 0
        load(old, today)
        assertEquals(1, reads)
        failing = emptySet()
        reads = 0
        load(old, today)
        assertEquals(2, reads)
        reads = 0
        load(old, today)
        assertEquals(1, reads)
    }

    @Test
    fun aDayOnlyTheServerHasIsNotLookedForOverAndOver() {
        changingHealth()
        steps = null
        val old = today.minusDays(5)
        server.put(server.personal("alex", VitalsModule.id), "alex", EntryChange(ENTRY_DAY, old.toString(), Json.parseToJsonElement(stepDay(old).copy(exportedAt = LisbonTime.format(LisbonTime.dayRange(old).second)).encode())))
        repeat(2) { assertEquals(12L, load(old).days.single().activity.steps) }
        reads = 0
        assertEquals(12L, load(old).days.single().activity.steps)
        assertEquals(0, reads)
    }

    /** [date] as another phone sent it at [at]. */
    private fun sentByAnotherPhone(date: LocalDate, count: Long, at: Instant) {
        val day = stepDay(date).let { it.copy(exportedAt = LisbonTime.format(at), summary = it.summary.copy(steps = count)) }
        server.put(server.personal("alex", VitalsModule.id), "alex", EntryChange(ENTRY_DAY, date.toString(), Json.parseToJsonElement(day.encode())))
    }

    @Test
    fun todayOnAnotherPhoneIsAskedForAgain() {
        changingHealth()
        steps = null
        sentByAnotherPhone(today, 100, Clock.System.now().minus(1.hours))
        assertEquals(100L, load(today).days.single().activity.steps)
        sentByAnotherPhone(today, 9_000, Clock.System.now().plus(1.seconds))
        assertEquals(9_000L, load(today).days.single().activity.steps)
        // One read there before this look, but that arrived after it, counts as well.
        sentByAnotherPhone(today, 9_500, Clock.System.now().plus(2.seconds))
        assertEquals(9_500L, load(today).days.single().activity.steps)
        // An older copy there doesn't replace this one.
        sentByAnotherPhone(today, 50, Clock.System.now().minus(2.hours))
        assertEquals(9_500L, load(today).days.single().activity.steps)
    }

    @Test
    fun aCopyReadBeforeTheLastLookButSentAfterItIsTaken() {
        changingHealth()
        steps = null
        sentByAnotherPhone(today, 100, Clock.System.now().minus(5.hours))
        load(today)
        sentByAnotherPhone(today, 9_000, Clock.System.now().minus(1.hours))
        assertEquals(9_000L, load(today).days.single().activity.steps)
    }

    @Test
    fun aDayHealthConnectFailedToReadIsNotFinal() {
        val old = today.minusDays(3)
        sentByAnotherPhone(old, 2_000, LisbonTime.dayRange(old).first.plus(12.hours))
        HealthServer.gateway = { object : HealthGateway by health {
            override suspend fun readDay(date: LocalDate, exportedAt: Instant, activeTypes: Set<String>?): HealthDayDocument = error("Not now")
        } }
        assertEquals(2_000L, load(old).days.single().activity.steps)
        changingHealth()
        assertEquals(9_000L, load(old).days.single().activity.steps)
    }

    @Test
    fun aDayLeftHalfWayThroughIsReadAgain() {
        changingHealth()
        val old = today.minusDays(4)
        val store = LocalHealthStore(app.filesPath)
        store.writeDay(old, stepDay(old).copy(exportedAt = LisbonTime.format(LisbonTime.dayRange(old).first.plus(10.hours))).encode())
        store.markPending(old, "2026-12-01T10:00:00+00:00", null)
        sync()
        assertTrue("9000" in server.content(server.personal("alex", VitalsModule.id)).getValue("day/$old").toString())
        assertTrue(store.pendingDates().isEmpty())
    }

    @Test
    fun aTypeNotAllowedDoesNotHaveTheServersDaysReadOverAndOver() {
        changingHealth()
        steps = null
        failing = setOf("heartRate")
        val old = today.minusDays(5)
        sentByAnotherPhone(old, 9_000, LisbonTime.dayRange(old).second)
        load(old, today)
        reads = 0
        assertEquals(9_000L, load(old, today).days.first().activity.steps)
        assertEquals(1, reads)
    }

    @Test
    fun aPhoneWithNothingDoesNotEmptyTheDayAnotherSent() {
        changingHealth()
        steps = null
        sentByAnotherPhone(today, 9_000, Clock.System.now())
        sync()
        assertTrue("9000" in server.content(server.personal("alex", VitalsModule.id)).getValue("day/$today").toString())
    }

    @Test
    fun aDayLeftAsAFileGoesUpWhateverHealthConnectHasOfIt() = listOf(null, 1L).forEach { inHealthConnect ->
        changingHealth()
        steps = inHealthConnect
        val old = LocalDate.parse("2025-03-01")
        val store = LocalHealthStore(app.filesPath)
        store.writeDay(old, stepDay(old).encode())
        store.markPending(old, "2025-03-02T10:00:00+00:00", null)
        sync()
        val sent = server.content(server.personal("alex", VitalsModule.id)).getValue("day/$old").toString()
        assertTrue(sent, "\"steps\":12" in sent)
        assertTrue(store.pendingDates().isEmpty())
    }

    @Test
    fun healthStaysOnTheLatestDayWhenAnotherBegins() {
        fun days(last: LocalDate) = (3 downTo 0).map { VitalsDay.empty(last.minusDays(it)) }
        val tomorrow = days(today).last().date.plusDays(1)
        assertEquals(tomorrow, selectedAfter(today, days(today), days(tomorrow)))
        assertEquals(today.minusDays(1), selectedAfter(today.minusDays(1), days(today), days(tomorrow)))
        // Out of the days there are now.
        assertEquals(tomorrow, selectedAfter(today.minusDays(3), days(today), days(tomorrow)))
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
        assertTrue(store.pendingDates().isEmpty())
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
