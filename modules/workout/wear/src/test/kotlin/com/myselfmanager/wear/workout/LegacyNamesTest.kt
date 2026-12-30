package com.myselfmanager.wear.workout

import com.myselfmanager.app.wearlink.WearSession
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** What a watch app from before December 2026 saved still loads, under the new names. */
class LegacyNamesTest {
    @Test
    fun oldFilesAndStatusesReadUnderTheirNewNames() {
        val dir = Files.createTempDirectory("watch").toFile()
        try {
            val session = WearSession(date = "2026-11-25", day = "UA", planId = "my-1", startedAt = "a", finishedAt = "b")
            val item = Json.encodeToString(Finished.serializer(), Finished(session, "Treino A", "por-enviar"))
            File(dir, "treinos-feitos.json").writeText("""{"items":[$item]}""")
            File(dir, "treino-atual.json").writeText("{}")
            val store = WatchStore(dir)
            assertEquals(listOf(Finished.NOT_SENT), store.finished().map { it.status })
            assertTrue(File(dir, WatchStore.FINISHED_FILE).isFile)
            assertTrue(File(dir, WatchStore.CURRENT_FILE).isFile)
            assertFalse(File(dir, "treinos-feitos.json").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
