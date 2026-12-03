package com.myself.app.workout

import com.myself.app.nas.simpleMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ScreenHelpersTest {
    @Test
    fun syncStatusMessagesAreTranslated() {
        assertEquals("Nothing new to send.", simpleMessage("Nothing to upload."))
        assertEquals("Sync finished.", simpleMessage("Sync finished."))
        assertEquals("Sync finished.", simpleMessage("Uploaded 2: 2026-11-09, 2026-11-10."))
        assertEquals(
            "The NAS address must start with http:// or https://.",
            simpleMessage("NAS URL must start with http:// or https://."),
        )
        assertEquals("The NAS address isn't valid.", simpleMessage("NAS URL needs a host."))
        assertEquals("The NAS folder isn't valid. Check it in its settings, under NAS.", simpleMessage("Base folder is invalid"))
        assertEquals("Skipped 3 empty days.", simpleMessage("Skipped 3 empty days."))
    }

    @Test
    fun theAppsOwnLinesStayAsTheyAre() {
        assertEquals("NAS settings saved.", simpleMessage("NAS settings saved."))
        assertEquals("Talking to the NAS…", simpleMessage("Talking to the NAS…"))
        assertEquals("Connected. 30 days queued.", simpleMessage("Connected. 30 days queued."))
        assertEquals("Give Health Connect read access first.", simpleMessage("Give Health Connect read access first."))
        // Technical text is not shown, however it ends.
        assertEquals("Couldn't finish. Your data stays on the phone.", simpleMessage("Upload response was not JSON."))
        assertEquals("Couldn't finish. Your data stays on the phone.", simpleMessage("Connection reset"))
    }

    @Test
    fun plainLinesReadTheSameTwice() {
        listOf(
            "Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.",
            "Synology device token revoked.",
            "Synology needs a one-time code.",
            "Synology rejected the username or password (error 400).",
            "Health Connect permission denied.",
            "Health Connect is not available. Install or update it, then allow past data.",
            "NAS settings are incomplete.",
            "Sync history cleared.",
            "Connected to nas.local and signed in as me.",
            "Uploaded 1: 2026-11-09.",
            "Kept the files queued.",
            "Nothing to upload.",
            "Base folder is invalid",
            "NAS URL needs a host.",
            "NAS URL must start with http:// or https://.",
            "Synology upload failed (error 401).",
        ).forEach { raw ->
            val plain = simpleMessage(raw)
            assertEquals(plain, simpleMessage(plain), raw)
        }
    }

    /** Lines saved in the sync log by versions before December 2026 still read, in English now. */
    @Test
    fun oldPortugueseLinesStillRead() {
        assertEquals("The NAS can't be reached. Your data stays on the phone.", simpleMessage("O NAS não está acessível. Os dados ficam no telemóvel."))
        assertEquals("Sync finished.", simpleMessage("Sincronização concluída. Treinos enviados: 2."))
        assertEquals("Sync history cleared.", simpleMessage("Histórico de sincronização limpo."))
        assertEquals("The NAS isn't set up yet.", simpleMessage("Falta configurar o NAS."))
        assertEquals("Definições do NAS guardadas.", simpleMessage("Definições do NAS guardadas."))
        // Other old lines of the app's own show as they were written.
        assertEquals("A pasta tem de começar por /.", simpleMessage("A pasta tem de começar por /."))
    }

    @Test
    fun bestLiftsKeepsTheHeaviestDoneSetPerExercise() {
        val old = session("2026-11-02", "Agachamento", LoggedSet(60.0, 5, true), LoggedSet(80.0, 5, false))
        val recent = session("2026-11-09", "Agachamento", LoggedSet(70.0, 5, true))
        val bodyweight = session("2026-11-09", "Prancha", LoggedSet(null, 30, true))
        val lifts = bestLifts(listOf(old, recent, bodyweight))
        assertEquals(listOf("Agachamento" to 70.0), lifts)
    }

    @Test
    fun bestLiftsIsEmptyWithoutHistory() {
        assertTrue(bestLifts(emptyList()).isEmpty())
    }

    private fun session(date: String, name: String, vararg sets: LoggedSet) = WorkoutSession(
        date = date,
        week = 1,
        day = "A",
        finishedAt = "${date}T20:00:00+00:00",
        exercises = listOf(LoggedExercise(id = name, name = name, datasetName = name, sets = sets.toList())),
    )
}
