package com.myselfmanager.app.server

import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sharelink.MAX_BATCH
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.encodeUtf8
import okio.FileSystem
import okio.Path

/**
 * What a module that keeps records (a workout, a day of Mind or of health) has for its own space
 * on the server and hasn't sent yet. The phone is where they are made: each goes up once, and
 * waits here, across restarts, until a send works (offline, it waits). The same record queued
 * again replaces the one waiting. [restoreRecords] brings back those the phone lacks.
 *
 * Kept in [dir] (`server/<module>/queue/` in the app's files), a file per record, so a long
 * history (Health's) never sits whole in one file or in memory.
 */
class RecordQueue(private val fs: FileSystem, private val dir: Path) {
    private val lock = Mutex()

    /** Waits to go up: [changes] replace any of the same entry already waiting. */
    suspend fun add(changes: List<EntryChange>) = lock.withLock {
        if (changes.isEmpty()) return@withLock
        fs.createDirectories(dir)
        changes.forEach { change ->
            val file = dir / nameOf(change)
            val partial = dir / "${file.name}.partial"
            fs.write(partial) { writeUtf8(json.encodeToString(EntryChange.serializer(), change)) }
            fs.atomicMove(partial, file)
        }
    }

    /** How many wait to go up. */
    suspend fun size(): Int = lock.withLock { waitingFiles().size }

    /** Whether [change]'s record waits to go up, as it is or as it was. */
    fun has(change: EntryChange): Boolean = fs.exists(dir / nameOf(change))

    /** Whether any waits to go up, without waiting for a send under way. */
    fun waiting(): Boolean = runCatching { fs.list(dir).any { it.name.endsWith(SUFFIX) } }.getOrDefault(false)

    /**
     * Sends what waits to [spaceId], a batch at a time (at most [MAX_BATCH], and about [BUDGET]
     * characters); each batch the server took leaves the queue. Throws what stopped it (out of
     * reach, sign in again): the rest still waits. The number sent.
     */
    suspend fun send(client: ServerClient, spaceId: String): Int = lock.withLock {
        var sent = 0
        val files = waitingFiles()
        var at = 0
        while (at < files.size) {
            val batch = mutableListOf<Pair<Path, EntryChange>>()
            var size = 0
            while (at < files.size && batch.size < MAX_BATCH) {
                val file = files[at]
                val text = runCatching { fs.read(file) { readUtf8() } }.getOrNull()
                val change = text?.let { runCatching { json.decodeFromString(EntryChange.serializer(), it) }.getOrNull() }
                if (change == null) {
                    // Not readable (cut short): nothing to send.
                    fs.delete(file, mustExist = false)
                    at++
                    continue
                }
                if (batch.isNotEmpty() && size + text.length > BUDGET) break
                batch += file to change
                size += text.length
                at++
            }
            if (batch.isEmpty()) continue
            client.push(spaceId, batch.map { it.second })
            batch.forEach { (file, change) ->
                // Queued again while it went up: the newer one still waits.
                val now = runCatching { fs.read(file) { readUtf8() } }.getOrNull()
                if (now == null || now == json.encodeToString(EntryChange.serializer(), change)) fs.delete(file, mustExist = false)
            }
            sent += batch.size
        }
        sent
    }

    private fun waitingFiles(): List<Path> =
        if (!fs.exists(dir)) emptyList() else fs.list(dir).filter { it.name.endsWith(SUFFIX) }.sortedBy { it.name }

    private companion object {
        val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
        const val SUFFIX = ".json"

        /** About 2 MB in one push: a long history goes up in several. */
        const val BUDGET = 2_000_000

        /** The same entry, the same file; any id, a name every file system takes. */
        fun nameOf(change: EntryChange): String {
            val readable = "${change.collection}~${change.id}".filter { it.isLetterOrDigit() || it in "-_.~" }.take(80)
            val hash = "${change.collection}/${change.id}".encodeUtf8().sha1().hex().take(12)
            return "$readable~$hash$SUFFIX"
        }
    }
}

/**
 * What changed in [spaceId] after [since], of the [collections] asked for, as the server has it now
 * (the deleted ones left out): how a phone gets records back. Each page is given to [take] as it
 * comes, so a long history never sits whole in memory. How far it read, for the next [since].
 */
suspend fun restoreRecords(client: ServerClient, spaceId: String, collections: Set<String>, since: Long = 0, take: suspend (List<Entry>) -> Unit): Long {
    var from = since
    while (true) {
        val page = client.pull(spaceId, from)
        val kept = page.entries.filter { !it.deleted && it.data != null && it.collection in collections }
        if (kept.isNotEmpty()) take(kept)
        from = page.seq
        if (!page.more) return from
    }
}
