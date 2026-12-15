package com.myself.app.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.myself.app.export.LisbonTime
import com.myself.app.platform.PlatformContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.util.concurrent.TimeUnit

/**
 * WorkManager jobs. The unique work names and input keys are the ones earlier versions
 * used, so jobs already scheduled on a phone keep running after the update.
 */
actual object SyncScheduler {
    const val WORK_PERIODIC = "health-sync-every-6h"
    const val WORK_DAILY = "health-sync-daily-0600"
    const val WORK_IMMEDIATE = "health-sync-immediate"
    const val WORK_HISTORY = "health-sync-history"

    const val KEY_KIND = "kind"
    const val KEY_BACKFILL_DAYS = "backfillDays"
    const val KEY_PHASE = "phase"
    const val KEY_CURRENT = "current"
    const val KEY_DONE = "done"
    const val KEY_TOTAL = "total"
    const val KEY_UPLOADED = "uploaded"
    const val KEY_EMPTY = "empty"

    actual fun ensurePeriodic(context: PlatformContext) {
        val workManager = WorkManager.getInstance(context)
        val constraints = networkConstraints()
        val periodic = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_KIND to "periodic"))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        val delay = LisbonTime.delayUntil(hour = 6)
        val daily = PeriodicWorkRequestBuilder<SyncWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_KIND to "daily"))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniquePeriodicWork(
            WORK_PERIODIC,
            ExistingPeriodicWorkPolicy.KEEP,
            periodic,
        )
        workManager.enqueueUniquePeriodicWork(
            WORK_DAILY,
            ExistingPeriodicWorkPolicy.KEEP,
            daily,
        )
    }

    actual fun enqueue(context: PlatformContext, kind: String, backfillDays: Int) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(networkConstraints())
            .setInputData(
                workDataOf(
                    KEY_KIND to kind,
                    KEY_BACKFILL_DAYS to backfillDays,
                ),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_IMMEDIATE,
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    /**
     * User-started history export. Expedited so it leaves the queue immediately,
     * then the worker promotes itself to a long-running data-sync foreground
     * service. KEEP leaves a job that is already reading in place.
     */
    actual fun enqueueHistory(context: PlatformContext) {
        val request = OneTimeWorkRequestBuilder<HistoryBackfillWorker>()
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setConstraints(networkConstraints())
            .setInputData(workDataOf(KEY_KIND to "history"))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            WORK_HISTORY,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    /** A one-off sync or the history job counts while it is queued or running. */
    actual fun activity(context: PlatformContext): Flow<SyncActivity> {
        val manager = WorkManager.getInstance(context)
        return combine(
            manager.getWorkInfosForUniqueWorkFlow(WORK_IMMEDIATE),
            manager.getWorkInfosForUniqueWorkFlow(WORK_HISTORY),
        ) { immediate, history ->
            SyncActivity(
                syncing = immediate.any { it.isActiveOrQueued() },
                backingUp = history.any { it.isActiveOrQueued() },
            )
        }
    }

    private fun WorkInfo.isActiveOrQueued(): Boolean =
        state == WorkInfo.State.RUNNING || state == WorkInfo.State.ENQUEUED

    private fun networkConstraints(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}
