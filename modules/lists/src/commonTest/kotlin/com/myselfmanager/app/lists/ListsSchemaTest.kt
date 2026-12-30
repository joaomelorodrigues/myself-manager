package com.myselfmanager.app.lists

import com.myselfmanager.app.sharelink.EntrySchemas
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an assistant writes to Lists is checked against what Lists itself writes: every field, and no other. */
class ListsSchemaTest {
    @Test
    fun theSchemasAreListsOwnEntries() {
        val list = UserList("l1", "Films", kind = "films", color = 2, addAs = STATE_WANTED, sort = "title", createdOn = "2026-12-01")
        val record = SiteRecord(
            SOURCE_TMDB_MOVIE, "438631", "https://www.themoviedb.org/movie/438631", "https://example.com/a.jpg", "https://example.com/b.jpg",
            2021, "Denis Villeneuve", "Dune", "Paul Atreides…", listOf("Science Fiction"), 155,
        )
        val item = Item(
            id = "i1", listId = "l1", title = "Dune", done = true, status = STATE_DONE, rating = 5, note = "IMAX", progress = 1,
            addedOn = "2026-12-01", doneOn = "2026-12-14", record = record, pos = 2.0,
        )
        for ((key, data) in ListsFile(listOf(list), listOf(item)).entriesOf(null)) {
            assertEquals(emptyList(), EntrySchemas.check("lists", key.collection, key.id, data), key.toString())
            assertEquals(EntrySchemas.fields("lists", key.collection), data.jsonObject.keys, key.toString())
        }
        val recordFields = EntrySchemas.of("lists", ENTRY_ITEM)!!.getValue("properties").jsonObject.getValue("record").jsonObject.getValue("properties").jsonObject.keys
        assertEquals(recordFields, ListsFile(listOf(list), listOf(item)).entriesOf(null).values.last().jsonObject.getValue("record").jsonObject.keys)
    }
}
