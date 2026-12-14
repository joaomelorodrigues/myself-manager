package com.myself.app.server

import com.myself.app.sharelink.Entry
import com.myself.app.sharelink.EntryChange
import com.myself.app.sharelink.MAX_BATCH
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/**
 * What a module that keeps records (a workout, a day of Mind or of health) has for its own space
 * on the server and hasn't sent yet. The phone is where they are made: each goes up once, and
 * waits here, across restarts, until a send works (off the VPN, it waits). The same record queued
 * again replaces the one waiting. [restore] brings them all back to a phone that has none.
 *
 * Kept in [file] (`server/<module>/queue.json` in the app's files).
 */
class RecordQueue(private val fs: FileSystem, private val file: Path) {
    private val lock = Mutex()

    /** Waits to go up: [changes] replace any of the same entry already waiting. */
    suspend fun add(changes: List<EntryChange>) = lock.withLock {
        if (changes.isEmpty()) return@withLock
        val waiting = read().associateBy { EntryKey(it.collection, it.id) }.toMutableMap()
        changes.forEach { waiting[EntryKey(it.collection, it.id)] = it }
        write(waiting.values.toList())
    }

    /** How many wait to go up. */
    suspend fun size(): Int = lock.withLock { read().size }

    /**
     * Sends what waits to [spaceId], a batch at a time; each batch the server took leaves the
     * queue. Throws what stopped it (out of reach, sign in again): the rest still waits. The
     * number sent.
     */
    suspend fun send(client: ServerClient, spaceId: String): Int = lock.withLock {
        var sent = 0
        var waiting = read()
        while (waiting.isNotEmpty()) {
            val batch = waiting.take(MAX_BATCH)
            client.push(spaceId, batch)
            sent += batch.size
            waiting = waiting.drop(batch.size)
            write(waiting)
        }
        sent
    }

    private fun read(): List<EntryChange> {
        if (!fs.exists(file)) return emptyList()
        return runCatching { json.decodeFromString(QUEUE, fs.read(file) { readUtf8() }) }.getOrDefault(emptyList())
    }

    private fun write(changes: List<EntryChange>) {
        if (changes.isEmpty()) {
            fs.delete(file, mustExist = false)
            return
        }
        file.parent?.let(fs::createDirectories)
        val partial = file.parent!! / "${file.name}.partial"
        fs.write(partial) { writeUtf8(json.encodeToString(QUEUE, changes)) }
        fs.atomicMove(partial, file)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        val QUEUE = ListSerializer(EntryChange.serializer())
    }
}

/**
 * Everything in [spaceId] of the [collections] asked for, as the server has it now (the deleted
 * ones left out): a phone that has nothing gets its records back. Each page is given to [take]
 * as it comes, so a long history never sits whole in memory.
 */
suspend fun restoreRecords(client: ServerClient, spaceId: String, collections: Set<String>, take: suspend (List<Entry>) -> Unit): Int {
    var from = 0L
    var count = 0
    while (true) {
        val page = client.pull(spaceId, from)
        val kept = page.entries.filter { !it.deleted && it.data != null && it.collection in collections }
        if (kept.isNotEmpty()) take(kept)
        count += kept.size
        from = page.seq
        if (!page.more) return count
    }
}
