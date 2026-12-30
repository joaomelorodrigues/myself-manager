package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.testing.FakeServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * A space kept the same on each phone and on the server, entry by entry: what goes up, what comes
 * down, the later change of the same item staying, and a viewer's phone never sending.
 */
class EntrySyncTest {
    private val server = FakeServer()

    /** One phone's copy of a space. */
    private class Phone(override val collections: Set<String> = setOf("item")) : EntrySource {
        val data = linkedMapOf<EntryKey, JsonElement>()
        var writes = 0
        var reads = 0

        /** Runs as the phone's copy is read (the second read is the one after the server's answer). */
        var onRead: (Int) -> Unit = {}

        override fun read(): Map<EntryKey, JsonElement> {
            reads += 1
            onRead(reads)
            return data.toMap()
        }

        override fun write(changes: Map<EntryKey, JsonElement?>) {
            writes += 1
            changes.forEach { (key, value) -> if (value == null) data.remove(key) else data[key] = value }
        }

        operator fun set(id: String, text: String) {
            data[EntryKey("item", id)] = item(text)
        }

        fun texts(): Map<String, String> = data.filterKeys { it.collection == "item" }
            .map { (key, value) -> key.id to value.toString().substringAfter("\"text\":\"").substringBefore('"') }.toMap()
    }

    private class States : SpaceStates {
        val states = mutableMapOf<String, SpaceState>()
        override fun read(spaceId: String) = states[spaceId]
        override fun write(spaceId: String, state: SpaceState) {
            states[spaceId] = state
        }
        override fun remove(spaceId: String) {
            states.remove(spaceId)
        }
    }

    /** A phone's sync, with what it agreed on kept in memory. */
    private fun EntrySync(): EntrySync = EntrySync(States())

    private val space = server.space("alex", title = "Shopping", members = listOf("sam" to Role.EDITOR, "kim" to Role.VIEWER))
    private val alex = server.client("alex")
    private val sam = server.client("sam")

    @Test
    fun theFirstSyncSendsWhatThePhoneHas() = runTest {
        val phone = Phone().apply { this["1"] = "milk"; this["2"] = "eggs" }
        val result = EntrySync().sync(alex, space.id, phone, canEdit = true)
        assertEquals(EntrySyncResult(sent = 2, taken = 0), result)
        assertEquals(setOf("item/1", "item/2"), server.content(space).keys)
        // Its own changes don't come back as writes.
        assertEquals(0, phone.writes)
    }

    @Test
    fun changesGoBothWaysAndNothingIsSentTwice() = runTest {
        val alexPhone = Phone().apply { this["1"] = "milk" }
        val samPhone = Phone()
        val alexSync = EntrySync()
        val samSync = EntrySync()
        alexSync.sync(alex, space.id, alexPhone, canEdit = true)
        samSync.sync(sam, space.id, samPhone, canEdit = true)
        assertEquals(mapOf("1" to "milk"), samPhone.texts())

        samPhone["2"] = "bread"
        alexPhone["1"] = "oat milk"
        assertEquals(EntrySyncResult(1, 0), samSync.sync(sam, space.id, samPhone, canEdit = true))
        assertEquals(EntrySyncResult(1, 1), alexSync.sync(alex, space.id, alexPhone, canEdit = true))
        assertEquals(EntrySyncResult(0, 1), samSync.sync(sam, space.id, samPhone, canEdit = true))
        assertEquals(mapOf("1" to "oat milk", "2" to "bread"), alexPhone.texts())
        assertEquals(alexPhone.texts(), samPhone.texts())
        // Nothing new on either side: nothing goes, nothing comes.
        assertEquals(EntrySyncResult(0, 0), alexSync.sync(alex, space.id, alexPhone, canEdit = true))
        assertEquals(EntrySyncResult(0, 0), samSync.sync(sam, space.id, samPhone, canEdit = true))
    }

    @Test
    fun theSameItemChangedOnTwoPhonesKeepsTheLaterChange() = runTest {
        val alexPhone = Phone().apply { this["1"] = "milk" }
        val samPhone = Phone()
        val alexSync = EntrySync()
        val samSync = EntrySync()
        alexSync.sync(alex, space.id, alexPhone, canEdit = true)
        samSync.sync(sam, space.id, samPhone, canEdit = true)

        samPhone["1"] = "goat milk"
        alexPhone["1"] = "oat milk"
        samSync.sync(sam, space.id, samPhone, canEdit = true)
        // Alex's arrives later, so it stays: Alex keeps it, and Sam takes it.
        alexSync.sync(alex, space.id, alexPhone, canEdit = true)
        samSync.sync(sam, space.id, samPhone, canEdit = true)
        assertEquals(mapOf("1" to "oat milk"), alexPhone.texts())
        assertEquals(mapOf("1" to "oat milk"), samPhone.texts())
    }

    @Test
    fun deletionsGoBothWays() = runTest {
        val alexPhone = Phone().apply { this["1"] = "milk"; this["2"] = "eggs" }
        val samPhone = Phone()
        val alexSync = EntrySync()
        val samSync = EntrySync()
        alexSync.sync(alex, space.id, alexPhone, canEdit = true)
        samSync.sync(sam, space.id, samPhone, canEdit = true)

        alexPhone.data.remove(EntryKey("item", "1"))
        alexSync.sync(alex, space.id, alexPhone, canEdit = true)
        assertEquals(setOf("item/2"), server.content(space).keys)
        samSync.sync(sam, space.id, samPhone, canEdit = true)
        assertEquals(mapOf("2" to "eggs"), samPhone.texts())
    }

    @Test
    fun theFirstTimeTheServersCopyComesFirst() = runTest {
        server.put(space, "sam", change("1", "milk"), change("2", "eggs"))
        // A phone that had its own copy: what differs is taken from the server, its own new one goes up.
        val phone = Phone().apply { this["1"] = "old milk"; this["3"] = "jam" }
        val result = EntrySync().sync(alex, space.id, phone, canEdit = true)
        assertEquals(EntrySyncResult(sent = 1, taken = 2), result)
        assertEquals(mapOf("1" to "milk", "2" to "eggs", "3" to "jam"), phone.texts())
        assertEquals(setOf("item/1", "item/2", "item/3"), server.content(space).keys)
    }

    @Test
    fun theFieldsOrderOnTheServerChangesNothing() = runTest {
        server.reorderFields = true
        val phone = Phone().apply { data[EntryKey("item", "1")] = buildJsonObject { put("text", "milk"); put("done", false); put("qty", 2) } }
        val sync = EntrySync()
        sync.sync(alex, space.id, phone, canEdit = true)
        // A phone that had the same item: it agrees with the server's, whatever the order.
        val second = Phone().apply { data[EntryKey("item", "1")] = buildJsonObject { put("text", "milk"); put("done", false); put("qty", 2) } }
        assertEquals(EntrySyncResult(0, 0), EntrySync().sync(sam, space.id, second, canEdit = true))
        assertEquals(EntrySyncResult(0, 0), sync.sync(alex, space.id, phone, canEdit = true))
    }

    @Test
    fun aViewerNeverSendsAndGetsTheServersCopyBack() = runTest {
        server.put(space, "alex", change("1", "milk"))
        val kim = server.client("kim")
        val phone = Phone()
        val sync = EntrySync()
        sync.sync(kim, space.id, phone, canEdit = false)
        assertEquals(mapOf("1" to "milk"), phone.texts())

        phone["1"] = "beer"
        phone["9"] = "crisps"
        val before = space.seq
        sync.sync(kim, space.id, phone, canEdit = false)
        assertEquals(before, space.seq)
        assertEquals(mapOf("1" to "milk"), phone.texts())
    }

    @Test
    fun aRoleLoweredMeanwhilePutsTheServersCopyBack() = runTest {
        val phone = Phone().apply { this["1"] = "milk" }
        val sync = EntrySync()
        sync.sync(sam, space.id, phone, canEdit = true)
        space.members["sam"] = Role.VIEWER
        phone["1"] = "chocolate milk"
        // The phone still thinks it can edit: the server refuses, and its copy comes back.
        sync.sync(sam, space.id, phone, canEdit = true)
        assertEquals(mapOf("1" to "milk"), phone.texts())
        assertEquals(mapOf("item/1" to item("milk")), server.content(space))
    }

    @Test
    fun whatChangesOnThePhoneWhileItSyncsWaitsForTheNextOne() = runTest {
        val phone = Phone().apply { this["1"] = "milk" }
        val sync = EntrySync()
        sync.sync(alex, space.id, phone, canEdit = true)
        server.put(space, "sam", change("1", "goat milk"))
        // Changed on the phone between its first read and the server's answer.
        phone.onRead = { reads -> if (reads == 2) phone["1"] = "oat milk" }
        phone.reads = 0
        sync.sync(alex, space.id, phone, canEdit = true)
        assertEquals(mapOf("1" to "oat milk"), phone.texts())
        phone.onRead = {}
        sync.sync(alex, space.id, phone, canEdit = true)
        assertEquals(item("oat milk"), server.content(space).getValue("item/1"))
    }

    @Test
    fun entriesOfACollectionThePhoneDoesntKnowAreLeftAlone() = runTest {
        server.put(space, "sam", change("1", "milk"), EntryChange("note", "n1", item("from a newer app")))
        val phone = Phone()
        val sync = EntrySync()
        sync.sync(alex, space.id, phone, canEdit = true)
        assertEquals(setOf(EntryKey("item", "1")), phone.data.keys)
        sync.sync(alex, space.id, phone, canEdit = true)
        assertTrue("note/n1" in server.content(space))
    }

    @Test
    fun aLongFeedComesInPages() = runTest {
        server.pageSize = 3
        server.put(space, "sam", *(1..10).map { change("$it", "thing $it") }.toTypedArray())
        val phone = Phone()
        EntrySync().sync(alex, space.id, phone, canEdit = true)
        assertEquals(10, phone.data.size)
    }

    @Test
    fun aSpaceTheServerNoLongerHasForThePersonSaysSo() = runTest {
        val phone = Phone().apply { this["1"] = "milk" }
        val sync = EntrySync()
        sync.sync(sam, space.id, phone, canEdit = true)
        space.members.remove("sam")
        val refused = assertFailsWith<ServerRefused> { sync.sync(sam, space.id, phone, canEdit = true) }
        assertTrue(refused.spaceGone)
    }

    private companion object {
        fun item(text: String): JsonElement = buildJsonObject { put("text", text) }
        fun change(id: String, text: String) = EntryChange("item", id, item(text))
    }
}
