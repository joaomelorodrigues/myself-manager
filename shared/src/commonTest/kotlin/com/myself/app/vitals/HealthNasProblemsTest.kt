package com.myself.app.vitals

import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthStoreStatus
import com.myself.app.store.LocalHealthStore
import com.myself.app.testing.FakeHealth
import com.myself.app.testing.FakeNas
import com.myself.app.testing.MemoryProfile
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * A Health sync that fails tells where: Health Connect (or a day the NAS refused) is Health's own
 * problem, for its card on Home; a failed connection is the skeleton's, in the sync status. Either
 * way the log line says it was Health.
 */
class HealthNasProblemsTest {
    private val now = Instant.parse("2026-12-02T10:00:00Z")
    private lateinit var store: LocalHealthStore
    private var problem: String? = "an old problem"

    @BeforeTest
    fun setUp() {
        store = LocalHealthStore(useFakeFileSystem())
    }

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    private fun sync(health: HealthGateway, nas: FakeNas, profile: MemoryProfile = MemoryProfile()) =
        HealthSync(health, profile, store, problem = { problem = it }) { _, _ -> nas.client() }

    @Test
    fun healthConnectMissingIsHealthsProblemNotTheNass() = runTest {
        val missing = object : HealthGateway by FakeHealth() {
            override fun status() = HealthStoreStatus.NOT_INSTALLED
            override fun isAvailable() = false
        }
        val outcome = sync(missing, FakeNas()).run("manual", null, now)
        assertFalse(outcome.success)
        assertNotNull(problem)
        assertEquals("Health Connect isn't available.", problem)
        assertNull(store.snapshot().lastError)
        assertEquals("Health", store.log().first().module)
    }

    @Test
    fun aRefusedPasswordIsTheConnectionsAndLeavesHealthsCardAlone() = runTest {
        problem = null
        val nas = FakeNas().apply { login = """{"success":false,"error":{"code":400}}""" }
        val outcome = sync(FakeHealth(), nas).run("manual", null, now)
        assertFalse(outcome.success)
        assertNull(problem)
        assertTrue(store.snapshot().lastError!!.contains("username or password"))
    }

    @Test
    fun daysTheNasRefusedWaitOnThePhoneAndHealthsCardSaysWhy() {
        assertEquals(
            "2 days are on the phone, not on the NAS yet. The NAS account can't write to this folder.",
            healthProblem("Kept 2 on this phone to retry: 2026-12-01, 2026-12-02. Synology refused this file operation (error 407). Check the account's write permission.", waiting = 2),
        )
    }

    @Test
    fun aSyncThatWorksClearsHealthsProblem() = runTest {
        val outcome = sync(FakeHealth(), FakeNas()).run("manual", null, now)
        assertTrue(outcome.success, outcome.message)
        assertNull(problem)
        assertNull(store.snapshot().lastError)
        assertEquals("Health", store.log().first().module)
    }
}
