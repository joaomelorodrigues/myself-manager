package com.myself.app.migration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The server a module moving from the NAS gets by default: the NAS's own host, at the server's port. */
class NasToServerTest {
    @Test
    fun theNasHostAtTheServersPort() {
        assertEquals("http://192.168.1.20:4010", NasToServer.serverOnNas("https://192.168.1.20:5001"))
        assertEquals("http://nas.local:4010", NasToServer.serverOnNas(" nas.local:5000/webapi "))
        assertEquals("http://[fd00::2]:4010", NasToServer.serverOnNas("https://[fd00::2]:5001"))
        assertNull(NasToServer.serverOnNas("https://"))
    }
}
