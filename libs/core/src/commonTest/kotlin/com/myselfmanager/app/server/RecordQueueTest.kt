package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.testing.FakeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import okio.Path.Companion.toPath
import okio.fakefilesystem.FakeFileSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Records waiting on the phone until a send works, and brought back to a phone that has none. */
class RecordQueueTest {
    private val fs = FakeFileSystem()
    private val server = FakeServer()
    private val alex = server.client("alex")
    private val own = server.personal("alex", "workout")

    private fun queue() = RecordQueue(fs, "/files/server/workout/queue".toPath())

    private fun session(id: String, minutes: Int) = EntryChange("session", id, JsonPrimitive(minutes))

    @Test
    fun theSameRecordQueuedAgainReplacesTheOneWaiting() = runTest {
        queue().add(listOf(session("2026-12-14_A", 40), session("2026-12-13_B", 30)))
        queue().add(listOf(session("2026-12-14_A", 45)))
        assertEquals(2, queue().size())
        assertEquals(2, queue().send(alex, own.id))
        assertEquals(JsonPrimitive(45), server.content(own)["session/2026-12-14_A"])
        assertEquals(0, queue().size())
        assertFalse(queue().waiting())
    }

    @Test
    fun aLongHistoryGoesUpInSeveralPushes() = runTest {
        val day = JsonPrimitive("x".repeat(300_000))
        queue().add((1..20).map { EntryChange("day", "2026-11-${it.toString().padStart(2, '0')}", day) })
        assertTrue(queue().waiting())
        assertEquals(20, queue().send(alex, own.id))
        assertEquals(20, server.content(own).size)
        // About 2 MB a push: six records each, at most.
        assertTrue(server.requests.count { it.startsWith("POST /spaces/") && it.endsWith("/entries") } >= 3)
    }

    @Test
    fun offlineTheyWaitAndGoUpLater() = runTest {
        queue().add(listOf(session("2026-12-14_A", 40)))
        server.offline = true
        assertFailsWith<ServerUnreachable> { queue().send(alex, own.id) }
        assertEquals(1, queue().size())
        server.offline = false
        assertEquals(1, queue().send(alex, own.id))
    }

    @Test
    fun aPhoneWithNothingGetsItsRecordsBack() = runTest {
        server.pageSize = 2
        server.put(own, "alex", *(1..5).map { session("day-$it", it) }.toTypedArray(), EntryChange("session", "day-1", deleted = true))
        val back = mutableListOf<String>()
        val read = restoreRecords(alex, own.id, setOf("session")) { page -> back += page.map { it.id } }
        assertEquals(listOf("day-2", "day-3", "day-4", "day-5"), back)
        // Then only what is new.
        server.put(own, "alex", session("day-6", 6))
        back.clear()
        restoreRecords(alex, own.id, setOf("session"), read) { page -> back += page.map { it.id } }
        assertEquals(listOf("day-6"), back)
    }
}
