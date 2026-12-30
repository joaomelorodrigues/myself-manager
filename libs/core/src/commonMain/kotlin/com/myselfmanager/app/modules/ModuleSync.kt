package com.myselfmanager.app.modules

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.sync.HistoryProgress
import com.myselfmanager.app.sync.SyncOutcome

/**
 * A module's part in the syncs: what it keeps on the Myself Manager Server
 * ([com.myselfmanager.app.server.ModuleServer]). The skeleton schedules the syncs, runs the parts of the
 * modules that are on ([com.myselfmanager.app.sync.SyncRunner]) and keeps their log.
 */
interface ModuleSync {
    /** What its alerts tell, under their switch in its settings. */
    val alerts: String

    /**
     * Its part of a sync (the scheduled runs, or past days when [backfillDays] is set),
     * run only while the module is on. Null when it had nothing to say.
     */
    suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? = null

    /**
     * Its "Send now" (or "Sync now"), from its settings: what it has, now. What a sync does for
     * it, unless what it keeps goes up as it changes (Mind) and has nothing for a sync to do.
     * Null when it had nothing to send.
     */
    suspend fun sendNow(context: PlatformContext): SyncOutcome? = sync(context, "manual", null)

    /**
     * Sends its whole history, a day at a time, telling [onProgress] how far it is: the long job
     * the scheduler runs ([com.myselfmanager.app.sync.SyncScheduler.enqueueHistory]). Null for a module
     * with no history to send.
     */
    suspend fun sendHistory(context: PlatformContext, onProgress: suspend (HistoryProgress) -> Unit): SyncOutcome? = null
}
