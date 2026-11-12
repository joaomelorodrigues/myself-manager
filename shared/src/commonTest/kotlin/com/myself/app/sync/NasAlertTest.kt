package com.myself.app.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
    fun theSameProblemIsOnlyNotifiedOnce() {
        val alert = "O NAS não aceitou o nome ou a palavra-passe."
        assertTrue(shouldNotifyNas(before = null, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = null))
        assertTrue(shouldNotifyNas(before = "O NAS pediu o código do autenticador.", after = alert))
    }
}
