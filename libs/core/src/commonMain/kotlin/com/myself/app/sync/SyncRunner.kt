package com.myself.app.sync

import com.myself.app.export.LisbonTime
import com.myself.app.modules.ModuleSync
import com.myself.app.modules.modulesOn
import com.myself.app.nas.sanitizeNasMessage
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

data class SyncOutcome(
    val success: Boolean,
    val retry: Boolean,
    val message: String,
    /** The module already wrote this run's line in the sync log (Health, with the days it sent). */
    val logged: Boolean = false,
)

/** A module's part in a sync: its name for the log, what it does on the server, and its id. */
class SyncPart(val module: String, val sync: ModuleSync, val id: String = module)

/**
 * One sync, for the platform schedulers: each module that is on and keeps its data on the Myself
 * Server does its part ([ModuleSync.sync]) and the parts are told as one to the scheduler. With [only] (a module's id) it is that module's "Send now" ([ModuleSync.sendNow])
 * and nothing else.
 * Each part has its line in the log, named after its module: Health writes its own (with the days
 * it sent), the runner writes the others'. What failed, for the module's own reasons or the
 * connection's, is on its card on Home and in its settings ([com.myself.app.modules.NasProblems]).
 */
class SyncRunner(
    context: PlatformContext,
    private val only: String? = null,
    private val parts: () -> List<SyncPart> = {
        context.modulesOn()
            .filter { only == null || it.id == only }
            .mapNotNull { module -> module.server?.let { SyncPart(module.title, it, module.id) } }
    },
    private val store: LocalHealthStore = LocalHealthStore(context.filesPath),
) {
    private val appContext = context.appContext

    suspend fun run(kind: String, backfillDays: Int?): SyncOutcome = withContext(Dispatchers.IO) {
        val ran = parts()
        val outcomes = ran.mapNotNull { part ->
            val outcome = try {
                if (only != null) part.sync.sendNow(appContext) else part.sync.sync(appContext, kind, backfillDays)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SyncOutcome(success = false, retry = false, message = sanitizeNasMessage(e.message))
            }
            outcome?.let { part.module to it }
        }
        val at = LisbonTime.format(Clock.System.now())
        val unlogged = outcomes.filterNot { it.second.logged }
        for ((module, outcome) in unlogged) {
            store.appendLog(SyncLogEntry(at, kind, outcome.success, outcome.message.trim(), module = module))
        }
        if (outcomes.isEmpty()) {
            // A module's "Send now" with nothing new is still its line.
            val module = ran.singleOrNull()?.module.takeIf { only != null }
            store.appendLog(SyncLogEntry(at, kind, true, if (module != null) NOTHING_NEW else NOTHING_TO_SYNC, module = module))
            if (module != null) return@withContext SyncOutcome(success = true, retry = false, message = NOTHING_NEW)
        }
        val outcome = mergeSyncOutcomes(outcomes.map { it.second })
        // With no part that keeps the status (Health off), a run that worked is the last success.
        if (unlogged.isNotEmpty() && !outcome.logged && outcome.success) store.recordSuccess(at)
        outcome
    }
}

/**
 * The modules' parts of one sync as one, for the scheduler: it worked when every part did, is
 * tried again when a part asks for it, and tells the logged part (the one with the days it sent)
 * first.
 */
internal fun mergeSyncOutcomes(outcomes: List<SyncOutcome>): SyncOutcome {
    if (outcomes.isEmpty()) return SyncOutcome(success = true, retry = false, message = NOTHING_TO_SYNC)
    val ordered = outcomes.sortedByDescending { it.logged }
    val success = outcomes.all { it.success }
    return SyncOutcome(
        success = success,
        retry = !success && outcomes.any { it.retry },
        message = ordered.joinToString(" ") { it.message.trim() }.trim(),
        logged = outcomes.any { it.logged },
    )
}

const val NOTHING_TO_SYNC = "Nothing to sync."

/** A module's "Send now" that found nothing to send. */
const val NOTHING_NEW = "Nothing new to send."
