package com.myself.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.myself.app.export.LisbonTime
import java.util.concurrent.TimeUnit

object SyncScheduler {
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

    fun ensurePeriodic(context: Context) {
        val workManager = WorkManager.getInstance(context)
        val constraints = networkConstraints()
        val periodic = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setInputData(workDataOf(KEY_KIND to "periodic"))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        val delay = LisbonTime.delayUntil(hour = 6)
        val daily = PeriodicWorkRequestBuilder<SyncWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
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

    fun enqueue(context: Context, kind: String, backfillDays: Int = 0) {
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
    fun enqueueHistory(context: Context) {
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

    private fun networkConstraints(): Constraints =
        Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
}
