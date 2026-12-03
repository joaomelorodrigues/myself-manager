package com.myself.app.sync

import com.myself.app.store.LocalHealthStore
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

/** "Test connection" and the one-time code: a sign-in that works clears the old NAS error. */
class NasSignInTest {
    private lateinit var store: LocalHealthStore

    @BeforeTest
    fun setUp() {
        store = LocalHealthStore(useFakeFileSystem())
        store.recordSuccess(LAST_SUCCESS)
        store.recordError("2026-11-12T08:00:00+00:00", "Synology rejected the username or password (error 400).")
    }

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    @Test
    fun aWorkingTestConnectionClearsTheErrorAndKeepsTheLastSuccess() = runTest {
        val profile = MemoryProfile()
        assertNotNull(nasAlert(true, store.snapshot().lastError, profile.settings.otpNeeded))
        val nas = FakeNas(login = """{"success":true,"data":{"sid":"SID1"}}""")

        val result = signInToNas(profile, store, otpCode = null) { _, _ -> nas.client() }

        assertTrue(result is NasSignIn.Success, result.toString())
        val snapshot = store.snapshot()
        assertNull(snapshot.lastError)
        assertNull(snapshot.lastErrorAt)
        assertEquals(LAST_SUCCESS, snapshot.lastSuccessAt)
        assertNull(nasAlert(true, snapshot.lastError, profile.settings.otpNeeded))
        assertEquals(1, nas.logouts)
    }

    @Test
    fun aOneTimeCodeSignInClearsTheCodeFlagAndTheErrorAndALaterFailureShowsAgain() = runTest {
        store.recordError("2026-11-12T09:00:00+00:00", "Synology revoked the saved device token for Myself (error 403).")
        val profile = MemoryProfile(MemoryProfile().settings.copy(otpNeeded = true, deviceId = null))
        val nas = FakeNas(login = """{"success":true,"data":{"sid":"SID1","did":"DID-PHONE"}}""")

        val result = signInToNas(profile, store, otpCode = " 123456 ") { _, _ -> nas.client() }

        assertTrue(result is NasSignIn.Success, result.toString())
        assertTrue(nas.logins.single().contains("otp_code=123456"))
        assertFalse(profile.settings.otpNeeded)
        assertEquals("DID-PHONE", profile.settings.deviceId)
        assertNull(store.snapshot().lastError)
        assertEquals(LAST_SUCCESS, store.snapshot().lastSuccessAt)
        assertNull(nasAlert(true, store.snapshot().lastError, profile.settings.otpNeeded))

        // A real failure afterwards is shown again.
        store.recordError("2026-11-12T12:00:00+00:00", "Synology rejected the username or password (error 400).")
        assertEquals(
            "The NAS didn't accept the username or password.",
            nasAlert(true, store.snapshot().lastError, profile.settings.otpNeeded),
        )
    }

    @Test
    fun aFailedSignInLeavesTheErrorInPlace() = runTest {
        val profile = MemoryProfile()
        val nas = FakeNas(login = """{"success":false,"error":{"code":400}}""")

        val result = signInToNas(profile, store, otpCode = null) { _, _ -> nas.client() }

        assertTrue(result is NasSignIn.Failed, result.toString())
        assertEquals("Synology rejected the username or password (error 400).", store.snapshot().lastError)
    }

    @Test
    fun aCodeRequestKeepsTheErrorAndAsksForTheCode() = runTest {
        val profile = MemoryProfile()
        val nas = FakeNas(login = """{"success":false,"error":{"code":403}}""")

        val result = signInToNas(profile, store, otpCode = null) { _, _ -> nas.client() }

        assertTrue(result is NasSignIn.OtpRequired, result.toString())
        assertTrue(profile.settings.otpNeeded)
        assertNotNull(store.snapshot().lastError)
        assertEquals("The NAS asked for the authenticator code.", nasAlert(true, store.snapshot().lastError, true))
    }

    private companion object {
        const val LAST_SUCCESS = "2026-11-11T06:00:00+00:00"
    }
}
