package com.myselfmanager.app.lists

import com.myselfmanager.app.server.EntryKey
import com.myselfmanager.app.sharelink.Role
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Lists kept by entry on the Myself Manager Server: the items' places, the phone's changes put onto a file
 * a sync changed meanwhile, and which space each list and item goes to.
 */
class ListsSharingTest {
    private val shopping = UserList("shopping", "Shopping")
    private val films = UserList("films", "Films", kind = ListKind.FILMS.key)

    private fun item(id: String, listId: String = "shopping", pos: Double? = null, title: String = id) = Item(id, listId, title, pos = pos)

    private fun ListsFile.titles(listId: String = "shopping") = items.filter { it.listId == listId }.map { it.title }

    // ------------------------------------------------------------------ Places

    @Test
    fun anOlderFileGetsPlacesInItsOrderListByList() {
        val file = ListsFile(listOf(shopping, films), listOf(item("milk"), item("dune", "films"), item("eggs"))).ranked()
        assertEquals(listOf(1.0, 1.0, 2.0), file.items.map { it.pos })
        // Again: nothing changes.
        assertEquals(file, file.ranked())
    }

    @Test
    fun aDragChangesTheDraggedItemsPlaceOnly() {
        val file = ListsFile(listOf(shopping), listOf(item("a", pos = 1.0), item("b", pos = 2.0), item("c", pos = 3.0), item("d", pos = 4.0)))
        val dragged = file.reorder("d", "b").ranked()
        assertEquals(listOf("a", "d", "b", "c"), dragged.titles())
        assertEquals(listOf(1.0, 1.5, 2.0, 3.0), dragged.items.map { it.pos })
        // To the top, and to the bottom.
        assertEquals(0.0, file.reorder("c", "a").ranked().items.first { it.id == "c" }.pos)
        assertEquals(5.0, file.reorder("a", "d").ranked().items.first { it.id == "a" }.pos)
    }

    @Test
    fun aNewItemGoesAfterTheLastOfItsList() {
        val file = ListsFile(listOf(shopping), listOf(item("a", pos = 1.0), item("b", pos = 7.5)))
        assertEquals(8.5, file.copy(items = file.items + item("c")).ranked().items.last().pos)
    }

    @Test
    fun itemsTakeTheOrderOfTheirPlacesAndTiesTheSameOnEveryPhone() {
        val file = ListsFile(listOf(shopping), listOf(item("b", pos = 2.0), item("z", pos = 1.0), item("a", pos = 1.0)))
        assertEquals(listOf("a", "z", "b"), file.inPlaceOrder().titles())
    }

    // ------------------------------------------------------------------ A save over a sync

    @Test
    fun aSaveKeepsWhatASyncChangedMeanwhile() {
        val base = ListsFile(listOf(shopping), listOf(item("milk", pos = 1.0), item("eggs", pos = 2.0))).ranked()
        // On the page: eggs ticked off, bread added. Meanwhile someone renamed milk and added coffee.
        val mine = base.updateItem("eggs") { it.copy(done = true) }.let { it.copy(items = it.items + item("bread", pos = 3.0)) }
        val now = base.updateItem("milk") { it.copy(title = "Oat milk") }.let { it.copy(items = it.items + item("coffee", pos = 3.5)) }

        val saved = now.withChanges(base, mine)
        assertEquals(listOf("Oat milk", "eggs", "bread", "coffee"), saved.titles())
        assertTrue(saved.items.first { it.id == "eggs" }.done)
    }

    @Test
    fun aSaveWithNothingChangedOnThePageLeavesTheFileAsItIs() {
        val base = ListsFile(listOf(shopping), listOf(item("milk", pos = 1.0)))
        val now = base.copy(items = base.items + item("coffee", pos = 2.0))
        assertEquals(now, now.withChanges(base, base))
    }

    @Test
    fun whatThePageDeletedGoesAndWhatItChangedWinsOverADelete() {
        val base = ListsFile(listOf(shopping), listOf(item("milk", pos = 1.0), item("eggs", pos = 2.0)))
        val mine = base.copy(items = listOf(item("eggs", pos = 2.0, title = "Six eggs")))
        val now = base.copy(items = listOf(item("milk", pos = 1.0)))
        assertEquals(listOf("Six eggs"), now.withChanges(base, mine).titles())
    }

    // ------------------------------------------------------------------ Entries

    @Test
    fun eachSpaceHasItsListsAndTheirItemsWithoutWhatOnlyThePhoneKnows() {
        val shared = films.copy(spaceId = "s1", role = Role.EDITOR)
        val file = ListsFile(listOf(shopping, shared), listOf(item("milk", pos = 1.0), item("dune", "films", pos = 1.0)))

        val own = file.entriesOf(null)
        assertEquals(setOf(EntryKey(ENTRY_LIST, "shopping"), EntryKey(ENTRY_ITEM, "milk")), own.keys)
        val inSpace = file.entriesOf("s1")
        assertEquals(setOf(EntryKey(ENTRY_LIST, "films"), EntryKey(ENTRY_ITEM, "dune")), inSpace.keys)
        val list = inSpace.getValue(EntryKey(ENTRY_LIST, "films")).jsonObject
        assertFalse("spaceId" in list || "role" in list)
        assertEquals(JsonPrimitive("Films"), list["name"])
        // Nothing null is sent.
        assertFalse("doneOn" in inSpace.getValue(EntryKey(ENTRY_ITEM, "dune")).jsonObject)
    }

    @Test
    fun whatTheServerSendsIsKeptInItsSpace() {
        val file = ListsFile(listOf(shopping), listOf(item("milk", pos = 1.0)))
        val list = buildJsonObject {
            put("id", "films")
            put("name", "Films")
            put("kind", "movies")
            put("spaceId", "elsewhere")
        }
        val dune = buildJsonObject {
            put("id", "dune")
            put("listId", "films")
            put("title", "Dune")
            put("pos", 1.0)
            put("someday", "a field of a newer app")
        }
        val taken = file.taking(mapOf(EntryKey(ENTRY_LIST, "films") to list, EntryKey(ENTRY_ITEM, "dune") to dune), "s1", Role.VIEWER)
        val films = taken.lists.first { it.id == "films" }
        assertEquals("s1", films.spaceId)
        assertEquals(Role.VIEWER, films.role)
        assertFalse(films.canEdit)
        assertEquals(listOf("Dune"), taken.titles("films"))
        // Unreadable: left out.
        assertEquals(taken, taken.taking(mapOf(EntryKey(ENTRY_ITEM, "x") to JsonPrimitive("??")), "s1", Role.VIEWER))
    }

    @Test
    fun anItemMovedToAListSharedElsewhereIsntDeletedByItsOldSpace() {
        val shared = films.copy(id = "groceries", spaceId = "s1", role = Role.EDITOR)
        // Another phone moved milk from the person's own list to the shared one: it arrives in s1 first.
        val file = ListsFile(listOf(shopping, shared), listOf(item("milk", pos = 1.0)))
        val moved = item("milk", "groceries", pos = 1.0)
        val fromShared = file.taking(mapOf(EntryKey(ENTRY_ITEM, "milk") to entry(moved)), "s1", Role.EDITOR)
        assertEquals("groceries", fromShared.items.single().listId)
        // Then its own space says it went from there: it stays, in the shared list.
        val fromOwn = fromShared.taking(mapOf(EntryKey(ENTRY_ITEM, "milk") to null), null, null)
        assertEquals(listOf("milk"), fromOwn.titles("groceries"))
    }

    @Test
    fun aListDeletedOnTheServerGoesWithItsItems() {
        val shared = shopping.copy(spaceId = "s1", role = Role.EDITOR)
        val file = ListsFile(listOf(shared), listOf(item("milk", pos = 1.0), item("eggs", pos = 2.0)))
        val taken = file.taking(mapOf(EntryKey(ENTRY_LIST, "shopping") to null, EntryKey(ENTRY_ITEM, "milk") to null), "s1", Role.EDITOR)
        assertTrue(taken.lists.isEmpty())
        assertTrue(taken.items.isEmpty())
        // The person's own space can't delete a shared list.
        assertEquals(file.lists, file.taking(mapOf(EntryKey(ENTRY_LIST, "shopping") to null), null, null).lists)
    }

    // ------------------------------------------------------------------ Shared lists

    @Test
    fun nothingChangesInAListThePersonMayOnlyView() {
        val viewed = shopping.copy(spaceId = "s1", role = Role.VIEWER)
        val file = ListsFile(listOf(viewed, films), listOf(item("milk", pos = 1.0), item("dune", "films", pos = 1.0)))
        assertFalse(file.onlyEditable(file.updateItem("milk") { it.copy(done = true) }))
        assertFalse(file.onlyEditable(file.updateList("shopping") { it.copy(name = "Mine") }))
        assertFalse(file.onlyEditable(file.updateItem("dune") { it.copy(listId = "shopping") }))
        assertTrue(file.onlyEditable(file.updateItem("dune") { it.copy(rating = 5) }))
    }

    @Test
    fun aRestoredBackupReplacesOnlyThePersonsOwnLists() {
        val shared = films.copy(spaceId = "s1", role = Role.EDITOR)
        val phone = ListsFile(listOf(shopping, shared), listOf(item("milk", pos = 1.0), item("dune", "films", pos = 1.0)))
        val backup = ListsFile(listOf(UserList("books", "Books")), listOf(item("emma", "books")))
        val restored = phone.withOwn(backup)
        assertEquals(listOf("books", "films"), restored.lists.map { it.id })
        assertEquals(listOf("emma", "dune"), restored.items.map { it.id })
        assertEquals(1.0, restored.items.first().pos)
    }

    @Test
    fun aCopyKeptOnLeavingIsThePersonsOwnUnderNewIds() {
        val shared = shopping.copy(spaceId = "s1", role = Role.EDITOR)
        var next = 0
        val left = ListsFile(listOf(shared), listOf(item("milk", pos = 1.0))).keepingCopy("shopping") { "n${++next}" }
        val list = left.lists.single()
        assertEquals("n1", list.id)
        assertNull(list.spaceId)
        assertNull(list.role)
        assertEquals(listOf(Item("n2", "n1", "milk", pos = 1.0)), left.items)
        assertEquals(setOf("s1"), ListsFile(listOf(shared)).withoutSpace("s9").lists.mapNotNull { it.spaceId }.toSet())
        assertTrue(ListsFile(listOf(shared), listOf(item("milk"))).withoutSpace("s1").items.isEmpty())
    }

    private fun entry(item: Item): JsonObject = ListsFile(listOf(UserList(item.listId, "")), listOf(item))
        .entriesOf(null).getValue(EntryKey(ENTRY_ITEM, item.id)) as JsonObject
}
