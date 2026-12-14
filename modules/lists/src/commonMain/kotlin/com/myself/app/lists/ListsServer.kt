package com.myself.app.lists

import com.myself.app.migration.NasToServer
import com.myself.app.modules.ModuleData
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.server.DocumentServer
import com.myself.app.server.EntryKey
import com.myself.app.server.EntrySource
import com.myself.app.server.ModuleSharing
import com.myself.app.sharelink.Role
import com.myself.app.sharelink.Space
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonObject

/** The kind of space a shared list is, on the Myself Server. */
const val KIND_LIST = "list"

/** Its entries there: a list, and an item of a list. */
const val ENTRY_LIST = "list"
const val ENTRY_ITEM = "item"

/**
 * Lists on the Myself Server: the person's own lists in their own space, and each shared list in a
 * space of its own ([KIND_LIST]) with the people it is shared with. Each list and each item is an
 * entry, so two phones changing different items never undo each other. Before its first sync it
 * takes its last copy on the NAS ([NasToServer]).
 */
val ListsServer = DocumentServer(
    module = { ListsModule },
    personal = { ListsEntries(ListsStore(it.filesPath), spaceId = null, role = null) },
    sharing = ListsSharing,
    before = { NasToServer.move(it, ListsModule, ListsNas) },
)

/** How Lists shares: one list per space. */
object ListsSharing : ModuleSharing {
    override val kind = KIND_LIST
    override val noun = "list"

    /** A list just joined, for the page to open once it is on the phone. */
    val joined = MutableStateFlow<String?>(null)

    /** Why a list went from the phone ("no longer shared"), for the page to say once. */
    val notice = MutableStateFlow<String?>(null)

    override fun kept(context: PlatformContext): Set<String> =
        ListsStore(context.filesPath).read().lists.mapNotNullTo(mutableSetOf()) { it.spaceId }

    override fun source(context: PlatformContext, space: Space): EntrySource {
        val store = ListsStore(context.filesPath)
        // A role changed on the server shows on the phone at once, even with nothing else new.
        val before = store.read()
        val after = store.update { file -> file.copy(lists = file.lists.map { if (it.spaceId == space.id && it.role != space.role) it.copy(role = space.role) else it }) }
        if (after != before) ModuleData.changed(ListsModule.id)
        return ListsEntries(store, space.id, space.role)
    }

    /**
     * An owner's list stays, as their own (they stopped sharing it, here or on another phone); anyone
     * else's goes, and the page says why.
     */
    override fun gone(context: PlatformContext, spaceId: String) {
        val store = ListsStore(context.filesPath)
        val list = store.read().lists.firstOrNull { it.spaceId == spaceId }
        store.update { file ->
            if (list?.role == Role.OWNER) file.updateList(list.id) { it.copy(spaceId = null, role = null) } else file.withoutSpace(spaceId)
        }
        ModuleData.changed(ListsModule.id)
        if (list != null && list.role != Role.OWNER) notice.value = "“${list.name}” is no longer shared with you."
    }

    override fun open(spaceId: String) {
        joined.value = spaceId
    }

    override fun title(context: PlatformContext, spaceId: String): String? =
        ListsStore(context.filesPath).read().lists.firstOrNull { it.spaceId == spaceId }?.name
}

/**
 * The lists of one space as entries: the person's own ([spaceId] null) or a shared one's. An item
 * goes where its list is, so moving it to a list shared elsewhere takes it out of one space and
 * into the other.
 */
internal class ListsEntries(
    private val store: ListsStore,
    private val spaceId: String?,
    private val role: Role?,
) : EntrySource {
    override val collections = setOf(ENTRY_LIST, ENTRY_ITEM)

    override fun read(): Map<EntryKey, JsonElement> = store.read().entriesOf(spaceId)

    override fun write(changes: Map<EntryKey, JsonElement?>) {
        store.update { it.taking(changes, spaceId, role) }
    }
}

private val entryJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

/** What only the phone knows about a list, never sent: where it is shared and the person's role. */
private val PHONE_ONLY = setOf("spaceId", "role")

/** [spaceId]'s lists and their items, as the server keeps them. */
internal fun ListsFile.entriesOf(spaceId: String?): Map<EntryKey, JsonElement> {
    val here = lists.filter { it.spaceId == spaceId }
    val ids = here.mapTo(HashSet()) { it.id }
    return buildMap {
        here.forEach { list ->
            val json = entryJson.encodeToJsonElement(list).jsonObject
            put(EntryKey(ENTRY_LIST, list.id), JsonObject(json - PHONE_ONLY))
        }
        items.filter { it.listId in ids }.forEach { put(EntryKey(ENTRY_ITEM, it.id), entryJson.encodeToJsonElement(it)) }
    }
}

/**
 * What the server sent for [spaceId] kept in the file. A list or an item comes in wherever it was
 * on the phone (it may have moved here from another space); one deleted there goes only if it is
 * still in [spaceId] here, or nowhere (an item whose list went). An item of a list that went goes
 * with it. An entry the phone can't read is left out.
 */
internal fun ListsFile.taking(changes: Map<EntryKey, JsonElement?>, spaceId: String?, role: Role?): ListsFile {
    val lists = lists.toMutableList()
    val items = items.toMutableList()
    val dropped = HashSet<String>()
    fun spaceOf(listId: String): String? = lists.firstOrNull { it.id == listId }?.spaceId
    fun listed(listId: String): Boolean = lists.any { it.id == listId }
    for ((key, value) in changes) {
        when (key.collection) {
            ENTRY_LIST -> {
                val at = lists.indexOfFirst { it.id == key.id }
                if (value == null) {
                    if (at >= 0 && lists[at].spaceId == spaceId) {
                        lists.removeAt(at)
                        dropped += key.id
                    }
                } else {
                    val list = runCatching { entryJson.decodeFromJsonElement<UserList>(value) }.getOrNull()
                        ?.takeIf { it.id == key.id }?.copy(spaceId = spaceId, role = role) ?: continue
                    if (at >= 0) lists[at] = list else lists += list
                }
            }
            ENTRY_ITEM -> {
                val at = items.indexOfFirst { it.id == key.id }
                if (value == null) {
                    if (at >= 0 && (!listed(items[at].listId) || spaceOf(items[at].listId) == spaceId)) items.removeAt(at)
                } else {
                    val item = runCatching { entryJson.decodeFromJsonElement<Item>(value) }.getOrNull()?.takeIf { it.id == key.id } ?: continue
                    if (at >= 0) items[at] = item else items += item
                }
            }
        }
    }
    items.removeAll { it.listId in dropped }
    return ListsFile(lists, items).inPlaceOrder().ranked()
}

/** Without [spaceId]'s lists and their items. */
internal fun ListsFile.withoutSpace(spaceId: String): ListsFile {
    val gone = lists.filter { it.spaceId == spaceId }.mapTo(HashSet()) { it.id }
    if (gone.isEmpty()) return this
    return ListsFile(lists.filterNot { it.id in gone }, items.filterNot { it.listId in gone })
}

/**
 * A shared list left with a copy kept: it becomes the person's own, under new ids, so it never
 * mixes with the shared one (should they be invited again).
 */
internal fun ListsFile.keepingCopy(listId: String, newId: () -> String): ListsFile {
    val list = lists.firstOrNull { it.id == listId } ?: return this
    val copy = list.copy(id = newId(), spaceId = null, role = null)
    val items = items.map { if (it.listId == listId) it.copy(id = newId(), listId = copy.id) else it }
    return ListsFile(lists.map { if (it.id == listId) copy else it }, items)
}

/** Whether going to [after] changes nothing in a list the person may only view, nor any of its items. */
internal fun ListsFile.onlyEditable(after: ListsFile): Boolean {
    val viewOnly = (lists + after.lists).filterNot { it.canEdit }.mapTo(HashSet()) { it.id }
    if (viewOnly.isEmpty()) return true
    val listsBefore = lists.associateBy { it.id }
    val listsAfter = after.lists.associateBy { it.id }
    if (viewOnly.any { listsBefore[it] != listsAfter[it] }) return false
    val itemsBefore = items.associateBy { it.id }
    val itemsAfter = after.items.associateBy { it.id }
    return (itemsBefore.keys + itemsAfter.keys).none { id ->
        val was = itemsBefore[id]
        val now = itemsAfter[id]
        was != now && (was?.listId in viewOnly || now?.listId in viewOnly)
    }
}

/**
 * [own]'s lists (a backup restored, the NAS's last copy) in place of the person's own, with the
 * shared lists as the phone has them: those are the server's, and one missing from [own] must not
 * be deleted for everyone in it.
 */
internal fun ListsFile.withOwn(own: ListsFile): ListsFile {
    val shared = lists.filter { it.shared }
    val sharedIds = shared.mapTo(HashSet()) { it.id }
    val ownLists = own.lists.filter { !it.shared && it.id !in sharedIds }
    val ownIds = ownLists.mapTo(HashSet()) { it.id }
    return ListsFile(ownLists + shared, own.items.filter { it.listId in ownIds } + items.filter { it.listId in sharedIds }).ranked()
}
