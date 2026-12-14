package com.myself.app.sync

import com.myself.app.modules.Modules
import com.myself.app.platform.PlatformContext

/** Where a module's whole history is on its way to the NAS, for a progress notification or screen. */
data class HistoryProgress(
    val currentDate: String?,
    val doneDays: Int,
    val totalDays: Int,
    val uploaded: Int,
    val emptyDays: Int,
    /** Days left alone because their file was already on the NAS. */
    val alreadyOnNas: Int = 0,
)

/**
 * Sends the whole history of the module that has one ([com.myself.app.modules.ModuleNas.sendHistory]:
 * Health's), as the scheduler's long job runs it: Android's foreground job, iOS's background task.
 */
suspend fun sendHistory(context: PlatformContext, onProgress: suspend (HistoryProgress) -> Unit = {}): SyncOutcome =
    Modules.all.firstNotNullOfOrNull { (it.server ?: it.nas)?.sendHistory(context, onProgress) }
        ?: SyncOutcome(success = true, retry = false, message = "No history to send.")
