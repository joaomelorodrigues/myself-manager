package com.myself.app.sync

import com.myself.app.modules.Modules
import com.myself.app.platform.PlatformContext

/** Where a module's whole history is on its way to the server, for a progress notification or screen. */
data class HistoryProgress(
    val currentDate: String?,
    val doneDays: Int,
    val totalDays: Int,
    val uploaded: Int,
    val emptyDays: Int,
    /** Days left alone because they were already sent. */
    val alreadyOnNas: Int = 0,
)

/**
 * Sends the whole history of the module that has one ([com.myself.app.modules.ModuleSync.sendHistory]:
 * Health's), as the scheduler's long job runs it: Android's foreground job, iOS's background task.
 */
suspend fun sendHistory(context: PlatformContext, onProgress: suspend (HistoryProgress) -> Unit = {}): SyncOutcome =
    Modules.all.firstNotNullOfOrNull { it.server?.sendHistory(context, onProgress) }
        ?: SyncOutcome(success = true, retry = false, message = "No history to send.")
