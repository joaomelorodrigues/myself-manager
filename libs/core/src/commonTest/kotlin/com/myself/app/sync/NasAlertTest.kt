package com.myself.app.sync

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NasAlertTest {
    @Test
    fun theSameProblemIsOnlyNotifiedOnce() {
        val alert = "The NAS did not accept the name or password."
        assertTrue(shouldNotifyNas(before = null, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = alert))
        assertFalse(shouldNotifyNas(before = alert, after = null))
        assertTrue(shouldNotifyNas(before = "The NAS asked for the authenticator code.", after = alert))
    }
}
