package com.myselfmanager.server

import com.myselfmanager.app.sharelink.ApiError
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.MediaRef
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.sharelink.ServerEvent
import com.myselfmanager.app.sharelink.TYPE_SPACE
import io.ktor.client.call.body
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import java.nio.file.Files
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntriesTest {
    @Test
    fun aPullCanAskForSomeCollectionsOnly() = serverTest {
        val space = sharedSpace("ana")
        push("ana", space.id, item("1", "Milk"), EntryChange("food", "2026-12-14", data("Soup")), item("2", "Bread"))
        val food = pull("ana", space.id, collections = listOf("food"))
        assertEquals(listOf("2026-12-14"), food.entries.map { it.id })
        // Where the feed is, all of it: the next pull starts after what it skipped too.
        assertEquals(3, food.seq)
        assertEquals(listOf("1", "2"), pull("ana", space.id, collections = listOf("item", "list")).entries.map { it.id })
    }

    @Test
    fun oneEntryIsReadAsItIsNow() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.VIEWER)
        push("ana", space.id, item("1", "Milk"), item("1", "Oat milk"), item("2", "Bread"), deleted("2"))
        val one = client.get("/spaces/${space.id}/entries/item/1") { signedInAs("rui") }
        assertEquals(HttpStatusCode.OK, one.status)
        assertEquals(data("Oat milk"), one.body<com.myselfmanager.app.sharelink.Entry>().data)
        assertTrue(client.get("/spaces/${space.id}/entries/item/2") { signedInAs("rui") }.body<com.myselfmanager.app.sharelink.Entry>().deleted)

        val missing = client.get("/spaces/${space.id}/entries/item/3") { signedInAs("rui") }
        assertEquals(HttpStatusCode.NotFound, missing.status)
        assertEquals(com.myselfmanager.app.sharelink.NO_ENTRY, missing.body<ApiError>().error)
        // Someone not in the space: as if there were none.
        val stranger = client.get("/spaces/${space.id}/entries/item/1") { signedInAs("eve") }
        assertEquals(HttpStatusCode.NotFound, stranger.status)
        assertEquals("not_found", stranger.body<ApiError>().error)
    }

    @Test
    fun theFeedGivesWhatChangedSinceInOrder() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR)
        val first = push("ana", space.id, item("1", "Milk"), item("2", "Bread"), item("3", "Eggs"))
        assertEquals(3, first.seq)
        assertEquals(listOf(1L, 2L, 3L), first.applied.map { it.seq })

        val all = pull("rui", space.id)
        assertEquals(3, all.seq)
        assertEquals(listOf("1", "2", "3"), all.entries.map { it.id })
        assertEquals(data("Milk"), all.entries.first().data)
        assertEquals("ana", all.entries.first().by)

        push("rui", space.id, item("1", "Milk", done = true), deleted("2"))
        val since = pull("ana", space.id, since = 3)
        assertEquals(5, since.seq)
        assertEquals(listOf("1" to 4L, "2" to 5L), since.entries.map { it.id to it.seq })
        assertEquals(data("Milk", done = true), since.entries[0].data)
        assertTrue(since.entries[1].deleted)
        assertNull(since.entries[1].data)
        assertEquals("rui", since.entries[1].by)

        assertTrue(pull("ana", space.id, since = 5).entries.isEmpty())
    }

    @Test
    fun theLastWriteWins() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR)
        push("ana", space.id, item("1", "Milk"))
        push("rui", space.id, item("1", "Oat milk"))
        push("ana", space.id, item("1", "Soy milk"), item("1", "Rice milk"))
        val entries = pull("rui", space.id).entries
        assertEquals(1, entries.size)
        assertEquals(data("Rice milk"), entries.single().data)
        assertEquals(4, entries.single().seq)
    }

    @Test
    fun viewersOnlyRead() = serverTest {
        val space = sharedSpace("ana", "eva" to Role.VIEWER)
        push("ana", space.id, item("1", "Milk"))
        val refused = pushRaw("eva", space.id, item("1", "Mine"))
        assertEquals(HttpStatusCode.Forbidden, refused.status)
        assertEquals("You can only view this.", refused.body<ApiError>().message)
        assertEquals(data("Milk"), pull("eva", space.id).entries.single().data)
    }

    @Test
    fun aLongFeedComesInPages() = serverTest {
        val space = newSpace("ana")
        push("ana", space.id, *(1..7).map { item("$it", "Thing $it") }.toTypedArray())
        val page1 = pull("ana", space.id, limit = 3)
        assertTrue(page1.more)
        assertEquals(3, page1.seq)
        val page2 = pull("ana", space.id, since = page1.seq, limit = 3)
        val page3 = pull("ana", space.id, since = page2.seq, limit = 3)
        assertFalse(page3.more)
        assertEquals(7, page3.seq)
        assertEquals((1..7).map { "$it" }, (page1.entries + page2.entries + page3.entries).map { it.id })
    }

    @Test
    fun aPhoneAheadOfTheServerGetsEverythingAgain() = serverTest {
        val space = newSpace("ana")
        push("ana", space.id, item("1", "Milk"))
        val again = pull("ana", space.id, since = 40)
        assertEquals(listOf("1"), again.entries.map { it.id })
        assertEquals(1, again.seq)
    }

    @Test
    fun aChangeMustBeWhole() = serverTest {
        val space = newSpace("ana")
        assertEquals(HttpStatusCode.BadRequest, pushRaw("ana", space.id, EntryChange("item", "1")).status)
        assertEquals(HttpStatusCode.BadRequest, pushRaw("ana", space.id, EntryChange("Bad Name", "1", data("x"))).status)
        assertEquals(HttpStatusCode.BadRequest, pushRaw("ana", space.id, EntryChange("item", "", data("x"))).status)
        val huge = buildJsonObject { put("text", JsonPrimitive("x".repeat(Store.MAX_ENTRY))) }
        assertEquals(HttpStatusCode.PayloadTooLarge, pushRaw("ana", space.id, EntryChange("item", "1", huge)).status)
        // Nothing was written.
        assertEquals(0, pull("ana", space.id).seq)
    }

    @Test
    fun filesAreKeptForTheSpacesPeople() {
        val media = Files.createTempDirectory("media")
        serverTest(media = media) {
            val space = sharedSpace("ana", "rui" to Role.EDITOR, "eva" to Role.VIEWER)
            val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 1, 2, 3)
            val upload = client.post("/spaces/${space.id}/media") {
                signedInAs("rui")
                contentType(ContentType.Image.PNG)
                setBody(png)
            }
            assertEquals(HttpStatusCode.Created, upload.status)
            val ref = upload.body<MediaRef>()
            assertEquals(Store.sha256(png), ref.sha256)

            val read = client.get("/media/${ref.id}") { signedInAs("eva") }
            assertEquals(HttpStatusCode.OK, read.status)
            assertEquals(ContentType.Image.PNG, read.headers["Content-Type"]?.let(ContentType::parse))
            assertContentEquals(png, read.readRawBytes())

            assertEquals(HttpStatusCode.NotFound, client.get("/media/${ref.id}") { signedInAs("zoe") }.status)
            val byViewer = client.post("/spaces/${space.id}/media") {
                signedInAs("eva")
                contentType(ContentType.Image.PNG)
                setBody(png)
            }
            assertEquals(HttpStatusCode.Forbidden, byViewer.status)
            val text = client.post("/spaces/${space.id}/media") {
                signedInAs("rui")
                contentType(ContentType.Text.Plain)
                setBody("hello")
            }
            assertEquals(HttpStatusCode.BadRequest, text.status)

            // The same file twice is one file.
            val again = client.post("/spaces/${space.id}/media") {
                signedInAs("ana")
                contentType(ContentType.Image.PNG)
                setBody(png)
            }.body<MediaRef>()
            assertEquals(ref.id, again.id)

            // Gone with its space, a moment later.
            client.delete("/spaces/${space.id}") { signedInAs("ana") }
            withContext(Dispatchers.IO) {
                withTimeout(10_000) { while (media.toFile().walk().any { it.isFile }) delay(20) }
            }
        }
    }

    @Test
    fun anObjectStoreThatHangsHoldsNobodyUp() {
        val hang = CountDownLatch(1)
        val media = Files.createTempDirectory("media")
        val hanging = object : MediaStore by FolderMediaStore(media) {
            override fun deleteSpace(module: String, spaceId: String) = hang.await()
        }
        try {
            serverTest(files = hanging) {
                // More than the database connections, and than the threads (64) they are used from.
                repeat(70) {
                    val space = newSpace("ana", title = "List $it")
                    assertEquals(HttpStatusCode.NoContent, client.delete("/spaces/${space.id}") { signedInAs("ana") }.status)
                }
                assertEquals(HttpStatusCode.OK, client.get("/spaces") { signedInAs("rui") }.status)
                hang.countDown()
            }
        } finally {
            hang.countDown()
        }
    }

    @Test
    fun theDailyCopyHasEverySpaceAndDropsTheGoneOnes() = serverTest {
        val personal = newSpace("ana", module = "tasks", kind = "personal", title = "Personal")
        push("ana", personal.id, EntryChange("task", "t1", buildJsonObject { put("name", JsonPrimitive("Call mum")) }))
        val shared = sharedSpace("ana", "rui" to Role.EDITOR)
        push("rui", shared.id, item("1", "Milk"), item("2", "Bread"), deleted("2"))

        val dir = Files.createTempDirectory("export")
        assertEquals(2, Exporter(store, dir).exportNow())
        val tasks = dir.resolve("tasks").listDirectoryEntries().single()
        assertEquals("personal - ana.json", tasks.name)
        assertTrue(tasks.readText().contains("\"Call mum\""))
        val lists = dir.resolve("lists").listDirectoryEntries().single()
        assertTrue(lists.name.startsWith("list - Groceries ("))
        val text = lists.readText()
        assertTrue(text.contains("\"Milk\""))
        assertFalse(text.contains("\"Bread\""))
        assertTrue(text.contains("\"role\": \"editor\""))

        client.delete("/spaces/${shared.id}") { signedInAs("ana") }
        assertEquals(1, Exporter(store, dir).exportNow())
        assertTrue(dir.resolve("lists").listDirectoryEntries().isEmpty())
    }

    @Test
    fun theSpacesPeopleHearOfAChange() = serverTest {
        val space = sharedSpace("ana", "rui" to Role.EDITOR)
        coroutineScope {
            val heard = CompletableDeferred<Unit>()
            val event = async {
                hub.deliveries.first { "rui" in it.to && it.event.type == TYPE_SPACE }.also { heard.complete(Unit) }
            }
            // Give the listener a moment to start.
            kotlinx.coroutines.delay(100)
            push("ana", space.id, item("1", "Milk"))
            withTimeout(5_000) { heard.await() }
            assertEquals(ServerEvent(TYPE_SPACE, space.id, 1), event.await().event)
            assertTrue("ana" in event.await().to)
        }
    }
}
