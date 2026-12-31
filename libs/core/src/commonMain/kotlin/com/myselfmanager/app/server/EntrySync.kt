package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.MAX_BATCH
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path

/** One entry of a space: its collection and its id there (`item` / `a1b2`). */
data class EntryKey(val collection: String, val id: String) {
    override fun toString(): String = "$collection/$id"

    companion object {
        /** Back from [toString]; the collection never has a `/`, the id may. */
        fun parse(text: String): EntryKey = EntryKey(text.substringBefore('/'), text.substringAfter('/'))
    }
}

/**
 * A module's data in one space, as entries: what the phone has ([read]) and how it takes what the
 * server sends ([write]). Only its [collections] are synced: an entry of a collection it doesn't
 * know (a newer app wrote it) is left alone, on the server and on the phone.
 */
interface EntrySource {
    val collections: Set<String>

    /** Everything the phone has in the space now. */
    fun read(): Map<EntryKey, JsonElement>

    /** Keeps what the server sent, all at once: a value for each entry, or null when it was deleted there. */
    fun write(changes: Map<EntryKey, JsonElement?>)
}

/**
 * What the phone and the server last agreed on for one space: how far into its feed the phone has
 * read ([seq]), and a fingerprint of each entry as the phone has it ([agreed], by
 * [EntryKey.toString]). What the phone changed since is what differs from it.
 */
@Serializable
data class SpaceState(val seq: Long = 0, val agreed: Map<String, String> = emptyMap())

/** Where [SpaceState]s are kept: a file per space in the app, memory in tests. */
interface SpaceStates {
    fun read(spaceId: String): SpaceState?
    fun write(spaceId: String, state: SpaceState)
    fun remove(spaceId: String)
}

/** One sync of a space: entries sent up, and entries taken on the phone. */
data class EntrySyncResult(val sent: Int, val taken: Int)

/**
 * The phone's copy of a space kept the same as the server's, entry by entry. A sync sends up what
 * changed on the phone since the last agreement, then reads the space's feed from where it left
 * off and takes what others changed. The server keeps the last change of each entry, so two people
 * editing different items never lose either; the same item, the later one stays.
 *
 * - The first time (no agreement yet), the server's copy comes first: an entry on both sides
 *   that differs is taken from the server, one only on the phone goes up.
 * - Someone who can only view never sends: what changed on the phone is put back as the server
 *   has it. A role lowered meanwhile (the server refuses) does the same.
 * - What changes on the phone while a sync runs isn't overwritten: it goes up the next time.
 */
class EntrySync(private val states: SpaceStates) {
    suspend fun sync(client: ServerClient, spaceId: String, source: EntrySource, canEdit: Boolean): EntrySyncResult =
        lockFor(spaceId).withLock { run(client, spaceId, source, canEdit, mirror = false) }

    /** The phone changed something in the space since they last agreed (or they never did). */
    fun hasChanges(spaceId: String, source: EntrySource): Boolean {
        val before = states.read(spaceId) ?: return true
        val local = source.read().filterKeys { it.collection in source.collections }
        return localChanges(local, local.mapValues { entryHash(it.value) }, before.agreed).isNotEmpty()
    }

    /** Forgets the space (left, removed, or it stopped being shared). */
    fun forget(spaceId: String) = states.remove(spaceId)

    private suspend fun run(client: ServerClient, spaceId: String, source: EntrySource, canEdit: Boolean, mirror: Boolean): EntrySyncResult {
        val known = source.collections
        val before = states.read(spaceId)
        val local = source.read().filterKeys { it.collection in known }
        val hashes = local.mapValues { entryHash(it.value) }
        val agreed = before?.agreed?.toMutableMap() ?: mutableMapOf()
        val changes = if (before == null) emptyList() else localChanges(local, hashes, agreed)
        // The server's whole copy first: the first time, or to put back what a viewer changed.
        val whole = before == null || mirror || (!canEdit && changes.isNotEmpty())
        val writes = mutableMapOf<EntryKey, JsonElement?>()
        var since = before?.seq ?: 0L
        val outgoing = mutableListOf<EntryChange>()
        if (whole) {
            val server = pullAll(client, spaceId, 0, known)
            since = server.seq
            agreed.clear()
            for ((key, entry) in server.entries) {
                val data = entry.data
                if (entry.deleted || data == null) {
                    if (key in local) writes[key] = null
                } else if (hashes[key] == entryHash(data)) {
                    agreed[key.toString()] = hashes.getValue(key)
                } else {
                    writes[key] = data
                }
            }
            val onlyHere = local.keys - server.entries.keys
            if (canEdit && !mirror) {
                onlyHere.forEach { key -> outgoing += EntryChange(key.collection, key.id, local.getValue(key)) }
            } else {
                onlyHere.forEach { key -> writes[key] = null }
            }
        } else if (canEdit) {
            outgoing += changes
        }
        val sentAt = mutableMapOf<EntryKey, Long>()
        try {
            outgoing.chunked(MAX_BATCH).forEach { batch ->
                val result = client.push(spaceId, batch)
                result.applied.forEach { sentAt[EntryKey(it.collection, it.id)] = it.seq }
            }
        } catch (e: ServerRefused) {
            // The role was lowered to Viewer since: the server's copy is put back.
            if (e.notAllowed && !mirror) return run(client, spaceId, source, canEdit = false, mirror = true)
            throw e
        }
        outgoing.forEach { change ->
            val key = EntryKey(change.collection, change.id)
            if (change.deleted) agreed.remove(key.toString()) else agreed[key.toString()] = hashes.getValue(key)
        }
        val news = pullAll(client, spaceId, since, known)
        since = news.seq
        for ((key, entry) in news.entries) {
            // Its own change coming back, or an older one: what the phone sent stays.
            if ((sentAt[key] ?: -1L) >= entry.seq) continue
            writes[key] = if (entry.deleted) null else entry.data
        }
        // What changed on the phone while this ran waits for the next sync, unless only the server's copy counts.
        val now = source.read().filterKeys { it.collection in known }
        val viewOnly = !canEdit || mirror
        val taken = writes.filter { (key, value) ->
            val current = now[key]
            val untouched = (current?.let(::entryHash)) == hashes[key]
            val differs = if (value == null) current != null else current == null || entryHash(value) != entryHash(current)
            if ((viewOnly || untouched) && !differs) current?.let { agreed[key.toString()] = entryHash(it) } ?: agreed.remove(key.toString())
            (viewOnly || untouched) && differs
        }
        if (taken.isNotEmpty()) {
            source.write(taken)
            val after = source.read()
            taken.keys.forEach { key ->
                val kept = after[key]
                if (kept != null) agreed[key.toString()] = entryHash(kept) else agreed.remove(key.toString())
            }
        }
        states.write(spaceId, SpaceState(since, agreed))
        return EntrySyncResult(sent = outgoing.size, taken = taken.size)
    }

    /** What the phone changed since the agreement: each entry that differs, and each that went. */
    private fun localChanges(local: Map<EntryKey, JsonElement>, hashes: Map<EntryKey, String>, agreed: Map<String, String>): List<EntryChange> {
        val changed = local.filter { (key, _) -> agreed[key.toString()] != hashes.getValue(key) }
            .map { (key, value) -> EntryChange(key.collection, key.id, value) }
        val gone = agreed.keys.map(EntryKey::parse).filter { it !in local }
            .map { EntryChange(it.collection, it.id, deleted = true) }
        return changed + gone
    }

    /** The feed after [since], all of it: the last change of each entry of the [known] collections, and how far it went. */
    private suspend fun pullAll(client: ServerClient, spaceId: String, since: Long, known: Set<String>): Pulled {
        val entries = linkedMapOf<EntryKey, Entry>()
        var from = since
        while (true) {
            val page = client.pull(spaceId, from)
            page.entries.filter { it.collection in known }.forEach { entries[EntryKey(it.collection, it.id)] = it }
            from = page.seq
            if (!page.more) return Pulled(page.seq, entries)
        }
    }

    private class Pulled(val seq: Long, val entries: Map<EntryKey, Entry>)

    private companion object {
        val locks = mutableMapOf<String, Mutex>()
        val locksLock = Mutex()

        // One sync of a space at a time, whoever started it (the app coming back, a live change, "Sync now").
        suspend fun lockFor(spaceId: String): Mutex = locksLock.withLock { locks.getOrPut(spaceId) { Mutex() } }
    }
}

/**
 * An entry's fingerprint, the same whatever order its fields come in (the server keeps them in an
 * order of its own): its JSON with every object's keys sorted.
 */
fun entryHash(value: JsonElement): String = canonical.encodeToString(JsonElement.serializer(), sorted(value)).encodeUtf8().sha1().hex()

private val canonical = Json

private fun sorted(value: JsonElement): JsonElement = when (value) {
    is JsonObject -> JsonObject(value.entries.sortedBy { it.key }.associate { it.key to sorted(it.value) })
    is JsonArray -> JsonArray(value.map(::sorted))
    is JsonPrimitive -> value
}

/** [SpaceState]s as files, one per space, in [dir] (`server/<module>/` in the app's files). */
class FileSpaceStates(private val fs: FileSystem, private val dir: Path) : SpaceStates {
    override fun read(spaceId: String): SpaceState? {
        val file = file(spaceId)
        if (!fs.exists(file)) return null
        return runCatching { json.decodeFromString(SpaceState.serializer(), fs.read(file) { readUtf8() }) }.getOrNull()
    }

    override fun write(spaceId: String, state: SpaceState) {
        fs.createDirectories(dir)
        val file = file(spaceId)
        val partial = dir / "${file.name}.partial"
        fs.write(partial) { writeUtf8(json.encodeToString(SpaceState.serializer(), state)) }
        fs.atomicMove(partial, file)
    }

    override fun remove(spaceId: String) {
        fs.delete(file(spaceId), mustExist = false)
    }

    private fun file(spaceId: String) = dir / "${spaceId.filter { it.isLetterOrDigit() || it == '-' || it == '_' }}.state.json"

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
    }
}
