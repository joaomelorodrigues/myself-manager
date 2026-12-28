package com.myself.app.server

import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleData
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.fileSystem
import com.myself.app.platform.preferences
import com.myself.app.sharelink.Entry
import com.myself.app.sharelink.EntryChange
import com.myself.app.sync.SyncOutcome

/**
 * The [ModuleServer] of a module that keeps records (Workout's sessions, Mind's days, Health's
 * days): each is made on the phone and goes up to the person's own space once ([record]), waiting
 * on the phone until a send works ([RecordQueue]).
 *
 * - The first time on the server, every record the phone has ([all]) is queued, so nothing made
 *   before goes missing.
 * - The first time, and whenever the phone has none ([isEmpty]: reset), it gets back from the
 *   server the ones it lacks ([restore]): one used before it signed in has some of its own already.
 * - [before] runs before each sync: what the module queues first (Workout's sessions from the
 *   watch, Health's days an older version left on the phone).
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
     * Records brought back from the server, a page at a time, for the module to keep beside its own;
     * how many it lacked. Null for a module that keeps none on the phone.
     */
    private val restore: (suspend (PlatformContext, List<Entry>) -> Int)?,
    private val before: suspend (PlatformContext, RecordQueue) -> Unit = { _, _ -> },
    private val after: suspend (PlatformContext, ServerSession, String) -> String? = { _, _, _ -> null },
    /** What its alerts are about, in its Server group. */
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

    override fun hasChanges(context: PlatformContext): Boolean = queue(context).waiting()

    /** One sync now: what waits goes up, and a phone with nothing gets its records back. Null when there was nothing to do. */
    suspend fun syncNow(context: PlatformContext): SyncOutcome? {
        val module = module()
        val queue = queue(context)
        before(context, queue)
        val (counts, read) = withModuleServer(context, module) { session ->
            val own = session.personalSpace(module.id)
            val prefs = context.preferences(FIRST_FILE)
            val key = "${session.account.server}|${session.account.userId}|${module.id}"
            if (!prefs.getBoolean(key, false)) {
                queue.add(all(context))
                prefs.edit().putBoolean(key, true).commit()
            }
            val sent = queue.send(session.client, own)
            var restored = 0
            if (restore != null && (isEmpty(context) || !prefs.getBoolean("$key|restored", false))) {
                restoreRecords(session.client, own, collections) { restored += restore(context, it) }
                prefs.edit().putBoolean("$key|restored", true).commit()
            }
            (sent to restored) to after(context, session, own)
        } ?: return null
        val (sent, restored) = counts
        if (restored > 0) ModuleData.changed(module.id)
        if (sent == 0 && restored == 0 && read == null) return null
        val parts = listOfNotNull(
            sent.takeIf { it > 0 }?.let { "$it sent" },
            restored.takeIf { it > 0 }?.let { "$it brought back from the server" },
            read,
        )
        return SyncOutcome(success = true, retry = false, message = "${module.title}: ${parts.joinToString(", ")}.")
    }

    private companion object {
        /** Whether the phone's own records were queued, and the server's brought back, once per account and module. */
        const val FIRST_FILE = "record_server"
    }
}
