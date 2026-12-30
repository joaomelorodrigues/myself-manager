package com.myselfmanager.app.sync

import com.myselfmanager.app.server.OUT_OF_REACH
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class SyncMessagesTest {
    @Test
    fun syncStatusMessagesAreTranslated() {
        assertEquals("Nothing new to send.", simpleMessage("Nothing to upload."))
        assertEquals("Sync finished.", simpleMessage("Sync finished."))
        assertEquals("Sync finished.", simpleMessage("Uploaded 2: 2026-11-09, 2026-11-10."))
        assertEquals("Skipped 3 empty days.", simpleMessage("Skipped 3 empty days."))
        // The server out of reach, as the sync says it or as the network does.
        assertEquals(OUT_OF_REACH, simpleMessage(OUT_OF_REACH))
        assertEquals(OUT_OF_REACH, simpleMessage("java.net.SocketException: Network is unreachable"))
    }

    @Test
    fun theAppsOwnLinesStayAsTheyAre() {
        assertEquals("Sending…", simpleMessage("Sending…"))
        assertEquals("Give Health Connect read access first.", simpleMessage("Give Health Connect read access first."))
        // What an older version wrote about the NAS reads as it was written.
        assertEquals(
            "Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.",
            simpleMessage("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected."),
        )
        // Technical text is not shown, however it ends.
        assertEquals("Couldn't finish. Your data stays on the phone.", simpleMessage("Upload response was not JSON."))
        assertEquals("Couldn't finish. Your data stays on the phone.", simpleMessage("Connection reset"))
        val coded = simpleMessage("Synology upload failed (error 401). DSM response: {\"error\":{\"code\":401}}")
        assertFalse("401" in coded || "DSM" in coded, coded)
    }

    @Test
    fun plainLinesReadTheSameTwice() {
        listOf(
            OUT_OF_REACH,
            "Synology device token revoked.",
            "Health Connect permission denied.",
            "Health Connect is not available. Install or update it, then allow past data.",
            "Sync history cleared.",
            "Uploaded 1: 2026-11-09.",
            "Kept the files queued.",
            "Nothing to upload.",
            "Synology upload failed (error 401).",
        ).forEach { raw ->
            val plain = simpleMessage(raw)
            assertEquals(plain, simpleMessage(plain), raw)
        }
    }

    /** Lines saved in the sync log by versions before December 2026 still read, in English now. */
    @Test
    fun oldPortugueseLinesStillRead() {
        assertEquals("Sync finished.", simpleMessage("Sincronização concluída. Treinos enviados: 2."))
        assertEquals("Sync history cleared.", simpleMessage("Histórico de sincronização limpo."))
        // Other old lines of the app's own show as they were written.
        assertEquals("A pasta tem de começar por /.", simpleMessage("A pasta tem de começar por /."))
    }

    @Test
    fun aLineForTheLogKeepsNoSecret() {
        assertEquals("POST /token?code=*** failed", redacted("POST /token?code=abc123 failed"))
        assertEquals("refresh_token=*** password=***", redacted("refresh_token=xyz password=hunter2"))
        assertEquals("Unknown error", redacted(null))
    }
}
