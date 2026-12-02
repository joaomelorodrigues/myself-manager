package com.myself.app.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.myself.app.backfill.BackfillCursor
import com.myself.app.platform.filesPath
import com.myself.app.shared.R
import com.myself.app.store.LocalHealthStore
import com.myself.app.vitals.HistoryBackfillRunner
import com.myself.app.vitals.HistoryProgress

/**
 * Foreground history export. Health Connect throttles background reads, so
 * this job posts a progress notification and stays in the foreground while
 * [HistoryBackfillRunner] pages through records and uploads one Lisbon day at a time.
 */
class HistoryBackfillWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(null)

    override suspend fun doWork(): Result {
        val store = LocalHealthStore(applicationContext.filesPath)
        try {
            setForeground(foreground(store.readBackfill()))
        } catch (_: Exception) {
            // The job still runs. Progress is kept in the cursor either way.
        }
        val outcome = HistoryBackfillRunner(applicationContext).run { progress -> publish(store, progress) }
        return when {
            outcome.retry -> Result.retry()
            outcome.success -> Result.success()
            else -> Result.failure()
        }
    }

    private suspend fun publish(store: LocalHealthStore, progress: HistoryProgress) {
        setProgress(
            workDataOf(
                SyncScheduler.KEY_CURRENT to (progress.currentDate ?: ""),
                SyncScheduler.KEY_DONE to progress.doneDays,
                SyncScheduler.KEY_TOTAL to progress.totalDays,
                SyncScheduler.KEY_UPLOADED to progress.uploaded,
                SyncScheduler.KEY_EMPTY to progress.emptyDays,
            ),
        )
        try {
            setForeground(foreground(store.readBackfill(), progress))
        } catch (_: Exception) {
            // A notification update must not abort a day that is already read.
        }
    }

    private fun foreground(cursor: BackfillCursor?, progress: HistoryProgress? = null): ForegroundInfo {
        val doneDays = progress?.doneDays ?: cursor?.doneDays ?: 0
        val total = progress?.totalDays ?: cursor?.totalDays ?: 0
        val uploaded = progress?.uploaded ?: cursor?.uploaded ?: 0
        val current = progress?.currentDate ?: cursor?.currentDate
        val onNas = progress?.alreadyOnNas ?: cursor?.alreadyOnNas ?: 0
        val onNasText = if (onNas > 0) " · $onNas already on the NAS" else ""
        val text = when {
            current != null && total > 0 -> "$current · $doneDays of $total days · $uploaded sent$onNasText"
            total > 0 -> "$doneDays of $total days · $uploaded sent$onNasText"
            else -> "Looking for the oldest record"
        }
        val notification = notification(text, doneDays, total)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun notification(text: String, doneDays: Int, total: Int): Notification {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Myself",
                NotificationManager.IMPORTANCE_LOW,
            )
            channel.description = "Shows while your health history goes to the NAS."
            manager.createNotificationChannel(channel)
        }
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setContentTitle("Myself")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (total > 0) {
            builder.setProgress(total, doneDays.coerceAtMost(total), false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    companion object {
        private const val CHANNEL_ID = "health_sync"
        private const val NOTIFICATION_ID = 43
    }
}
