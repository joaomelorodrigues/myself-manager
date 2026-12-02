package com.myself.app.sync

import com.myself.app.store.LocalHealthStore
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NasAlertTest {
    @Test
    fun withoutANasThereIsNothingToSay() {
        assertNull(nasAlert(configured = false, lastError = "Synology login failed: wrong password", otpNeeded = true))
    }

    @Test
    fun aRejectedPasswordNeedsThePerson() {
        assertEquals(
            "The NAS didn't accept the username or password.",
            nasAlert(configured = true, lastError = "Synology login failed: wrong username or password", otpNeeded = false),
        )
    }

    @Test
    fun aPendingCodeNeedsThePersonEvenWithoutAnError() {
        assertEquals("The NAS asked for the authenticator code.", nasAlert(configured = true, lastError = null, otpNeeded = true))
    }

    @Test
    fun anUnreachableNasRetriesQuietly() {
        assertNull(nasAlert(configured = true, lastError = "NAS unreachable: timeout", otpNeeded = false))
    }

    @Test
    fun aPartialUploadIsNotAnAlert() {
        assertNull(nasAlert(configured = true, lastError = "Uploaded, with some Health Connect types missing: 2026-11-09 (Sleep)", otpNeeded = false))
    }

    @Test
    fun aWrongFolderIsAnAlert() {
        assertNotNull(nasAlert(configured = true, lastError = "Destination folder does not exist", otpNeeded = false))
    }

    @Test
    fun aSuccessfulSignInClearsTheAlertAndALaterFailureBringsItBack() {
        val store = LocalHealthStore(useFakeFileSystem())
        try {
            store.recordError("2026-11-12T08:00:00+00:00", "Synology rejected the username or password (error 400).")
            assertNotNull(nasAlert(configured = true, lastError = store.snapshot().lastError, otpNeeded = false))
            store.clearError()
            assertNull(nasAlert(configured = true, lastError = store.snapshot().lastError, otpNeeded = false))
            store.recordError("2026-11-12T12:00:00+00:00", "Destination folder does not exist")
            assertNotNull(nasAlert(configured = true, lastError = store.snapshot().lastError, otpNeeded = false))
        } finally {
            restoreFileSystem()
        }
    }

    @Test
    fun theSameProblemIsOnlyNotifiedOnce() {
        val alert = "The NAS did not accept the name or password."
        assertTrue(shouldNotifyNas(before = null, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = null))
        assertTrue(shouldNotifyNas(before = "The NAS asked for the authenticator code.", after = alert))
    }
}
