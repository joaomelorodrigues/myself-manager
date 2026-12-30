package com.myselfmanager.app.sync

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ServerAlertsTest {
    @Test
    fun theSameProblemIsOnlyNotifiedOnce() {
        val alert = "Signed out of the server. Sign in again."
        assertTrue(isNewProblem(before = null, after = alert))
        assertFalse(isNewProblem(before = alert, after = alert))
        assertFalse(isNewProblem(before = alert, after = null))
        assertTrue(isNewProblem(before = "The server refused 1 workout.", after = alert))
    }
}
