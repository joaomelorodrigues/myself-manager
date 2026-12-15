package com.myself.app.migration

import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.UploadOneResult
import com.myself.app.server.RecordQueue
import com.myself.app.server.ServerUnreachable
import com.myself.app.sharelink.EntryChange
import com.myself.app.testing.FakeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

/** A module moving from the NAS to the Myself Server: the server it gets by default, and its records there taken once. */
class NasToServerTest {
    /** A NAS folder with [files] (name to text); [broken] can't be downloaded. */
    private class Folder(val files: Map<String, String>, val broken: String? = null) : NasUploadSession {
        override val deviceId: String? = null
        override suspend fun upload(file: NamedBytes): UploadOneResult = error("not here")
        override suspend fun listNames() = files.keys.toList()
        override suspend fun download(name: String): String = if (name == broken) throw ServerUnreachable("off") else files.getValue(name)
        override suspend fun close() {}
    }

    private fun read(folder: String, name: String, text: String): List<EntryChange> {
        if (!name.startsWith("day_")) return emptyList()
        return listOf(EntryChange("day", name.removePrefix("day_").removeSuffix(".json"), Json.parseToJsonElement(text)))
    }

    @Test
    fun everyRecordFileOnTheNasIsQueuedAndTheRestLeftOut() = runTest {
        val queue = RecordQueue(FakeFileSystem(), "/files/server/mind/queue".toPath())
        val folder = Folder(
            mapOf(
                "day_2026-11-01.json" to "{\"score\":1}",
                "day_2026-11-02.json" to "{\"score\":2}",
                "day_2026-11-03.json" to "not json",
                "summary.json" to "{}",
                "notes.txt" to "hello",
            ),
        )
        assertEquals(2, NasToServer.queueRecords(folder, "Mind", queue, ::read))
        val server = FakeServer()
        val own = server.personal("alex", "mind")
        assertEquals(2, queue.send(server.client("alex"), own.id))
        assertEquals(JsonPrimitive(2), (server.content(own).getValue("day/2026-11-02") as kotlinx.serialization.json.JsonObject)["score"])
    }

    @Test
    fun outOfReachHalfwayItThrowsToGoAgain() = runTest {
        val queue = RecordQueue(FakeFileSystem(), "/files/server/mind/queue".toPath())
        val folder = Folder(mapOf("day_2026-11-01.json" to "{}", "day_2026-11-02.json" to "{}"), broken = "day_2026-11-02.json")
        assertFailsWith<ServerUnreachable> { NasToServer.queueRecords(folder, "Mind", queue, ::read) }
        assertEquals(1, queue.size())
    }

    @Test
    fun theNasHostAtTheServersPort() {
        assertEquals("http://192.168.1.20:4010", NasToServer.serverOnNas("https://192.168.1.20:5001"))
        assertEquals("http://nas.local:4010", NasToServer.serverOnNas(" nas.local:5000/webapi "))
        assertEquals("http://[fd00::2]:4010", NasToServer.serverOnNas("https://[fd00::2]:5001"))
        assertNull(NasToServer.serverOnNas("https://"))
    }
}
