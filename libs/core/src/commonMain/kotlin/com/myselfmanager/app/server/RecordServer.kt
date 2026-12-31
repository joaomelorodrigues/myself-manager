package com.myselfmanager.app.server

import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleData
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.fileSystem
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.sync.SyncOutcome

/**
 * The [ModuleServer] of a module that keeps records (Workout's sessions, Mind's days, Health's
 * days): each is made on the phone and goes up to the person's own space once ([record]), waiting
 * on the phone until a send works ([RecordQueue]).
 *
 * - Before it sends, it gets back from the server what it lacks ([restore]): the first time and
 *   when the phone has none ([isEmpty]: reset), everything; then what changed since. A record that
 *   others add to (a day of Mind, on two phones) goes up with both. [alwaysRestore] does that on
 *   every sync, so a session an assistant logged comes down even when the phone has nothing to send.
 * - The first time on the server, every record the phone has ([all]) is queued, so nothing made
 *   before goes missing.
 * - [before] runs before each sync: what the module queues first (Workout's sessions from the
 *   watch, Health's days an older version left on the phone).
 * - [document] is what the person edits beside the records (Workout's plan), kept the same both
 *   ways in the same space ([EntrySync]), and live while the app is open.
 * - [after] runs after each send, in the same session: what the module reads from its space
 *   (Health, the food an assistant logged), in a few words for the sync's line; null for nothing.
 */
class RecordServer(
    private val module: () -> AppModule,
    /** The collections its records are in. */
    private val collections: Set<String>,
    /** Every record the phone has, as entries. */
    private val all: (PlatformContext) -> List<EntryChange>,
    private val isEmpty: (PlatformContext) -> Boolean,
    /**
     * Records brought back from the server, a page at a time, for the module to keep beside its own
     * or put together with them; how many it lacked. Null for a module that keeps none on the phone.
     */
    private val restore: (suspend (PlatformContext, List<Entry>) -> Int)?,
    private val before: suspend (PlatformContext, RecordQueue) -> Unit = { _, _ -> },
    private val after: suspend (PlatformContext, ServerSession, String) -> String? = { _, _, _ -> null },
    private val document: ((PlatformContext) -> EntrySource)? = null,
    /** Restore on every sync, not only when the phone is empty, first here, or has something to send. */
    private val alwaysRestore: Boolean = false,
    /** What its alerts are about, in its Sync group. */
    override val alerts: String = "When syncing with the server needs you",
) : ModuleServer {
    /** What waits on the phone to go up. */
    fun queue(context: PlatformContext) = RecordQueue(fileSystem, context.filesPath / "server" / module().id / "queue")

    /** [changes] wait to go up, and go with the next sync (a couple of seconds later while the app is open). */
    suspend fun record(context: PlatformContext, changes: List<EntryChange>) {
        if (changes.isEmpty()) return
        queue(context).add(changes)
        ServerSyncs.saved(context, module().id)
    }

    override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? =
        if (backfillDays != null) null else syncNow(context)

    override suspend fun sendNow(context: PlatformContext): SyncOutcome? = syncNow(context)

    override fun hasChanges(context: PlatformContext): Boolean {
        if (queue(context).waiting()) return true
        val own = context.knownPersonalSpace(module()) ?: return false
        return document?.let { EntrySync(context.spaceStates(module())).hasChanges(own, it(context)) } == true
    }

    override fun follows(context: PlatformContext): Set<String> =
        if (document == null) emptySet() else setOfNotNull(context.knownPersonalSpace(module()))

    /** One sync now: what waits goes up, and a phone with nothing gets its records back. Null when there was nothing to do. */
    suspend fun syncNow(context: PlatformContext): SyncOutcome? {
        val module = module()
        val queue = queue(context)
        before(context, queue)
        var edited = EntrySyncResult(0, 0)
        val (counts, read) = withModuleServer(context, module) { session ->
            val own = session.personalSpace(module.id)
            val prefs = context.preferences(FIRST_FILE)
            val key = "${session.account.server}|${session.account.userId}|${module.id}"
            val empty = isEmpty(context)
            var restored = 0
            if (restore != null && (alwaysRestore || empty || !prefs.contains("$key|seq") || queue.waiting())) {
                val before = hashes(all(context))
                val reached = prefs.getLong("$key|seq", 0L)
                val there = mutableMapOf<EntryKey, Pair<String, Long>>()
                val read = restoreRecords(session.client, own, collections, if (empty) 0L else reached) { page ->
                    restored += restore(context, page)
                    page.forEach { entry -> there[EntryKey(entry.collection, entry.id)] = entryHash(entry.data!!) to entry.seq }
                }
                // What goes up is what the phone had and the server hasn't: all of it the first time and when the
                // server went back (restored from a backup), then what others' made different. And what waits
                // goes as it is now, also when the server has it already: as it was, it would undo that.
                val again = !prefs.getBoolean(key, false) || read < reached
                val mine = all(context)
                val now = hashes(mine)
                queue.add(
                    mine.filter { change ->
                        val id = change.key
                        queue.has(change) || now[id] != there[id]?.first && id in before && (again || now[id] != before[id])
                    },
                )
                // One the phone didn't take (its own is under way, or it can't read it yet) is asked for again.
                val missing = there.filterKeys { it !in now }.values.minOfOrNull { it.second }
                prefs.edit().putBoolean(key, true).putLong("$key|seq", missing?.minus(1) ?: read).commit()
            }
            val sent = queue.send(session.client, own)
            document?.let { edited = syncDocument(session, own, EntrySync(context.spaceStates(module)), it(context)) }
            (sent to restored) to after(context, session, own)
        } ?: return null
        val (sent, restored) = counts
        if (restored > 0 || edited.taken > 0) ModuleData.changed(module.id)
        if (sent == 0 && restored == 0 && edited == EntrySyncResult(0, 0) && read == null) return null
        val parts = listOfNotNull(
            sent.takeIf { it > 0 }?.let { "$it sent" },
            restored.takeIf { it > 0 }?.let { "$it brought back from the server" },
            edited.takeIf { it != EntrySyncResult(0, 0) }?.let { "plan: ${syncLine(it).replaceFirstChar(Char::lowercase)}" },
            read,
        )
        return SyncOutcome(success = true, retry = false, message = "${module.title}: ${parts.joinToString(", ")}.")
    }

    /** [source] the same on both sides; once more when taking the server's made the phone change something of its own. */
    private suspend fun syncDocument(session: ServerSession, own: String, engine: EntrySync, source: EntrySource): EntrySyncResult {
        val first = engine.sync(session.client, own, source, canEdit = true)
        if (first.taken == 0 || !engine.hasChanges(own, source)) return first
        val second = engine.sync(session.client, own, source, canEdit = true)
        return EntrySyncResult(first.sent + second.sent, first.taken + second.taken)
    }

    companion object {
        /**
         * Per account and module: whether the phone's own records were queued, and how far (`|seq`) the
         * server's were read. Under a new name since December 2026: before, a backup imported after the
         * first sync never went up, so every phone looks once more.
         */
        private const val FIRST_FILE = "record_server_2"

        /** Records came to the phone from a backup: the next sync of each module sends those the server lacks. */
        fun lookAgain(context: PlatformContext) {
            context.preferences(FIRST_FILE).edit().clear().commit()
        }

        private val EntryChange.key get() = EntryKey(collection, id)

        private fun hashes(records: List<EntryChange>): Map<EntryKey, String> = records.associate { it.key to entryHash(it.data!!) }
    }
}
