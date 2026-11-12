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
            "O NAS não aceitou o nome ou a palavra-passe.",
            nasAlert(configured = true, lastError = "Synology login failed: wrong username or password", otpNeeded = false),
        )
    }

    @Test
    fun aPendingCodeNeedsThePersonEvenWithoutAnError() {
        assertEquals("O NAS pediu o código do autenticador.", nasAlert(configured = true, lastError = null, otpNeeded = true))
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
        val alert = "O NAS não aceitou o nome ou a palavra-passe."
        assertTrue(shouldNotifyNas(before = null, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = null))
        assertTrue(shouldNotifyNas(before = "O NAS pediu o código do autenticador.", after = alert))
    }
}
