package com.myselfmanager.app.sync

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
import com.myselfmanager.app.core.R

class SyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        try {
            setForeground(foregroundInfo())
        } catch (_: Exception) {
            // Periodic work started from the background cannot always post a
            // foreground service. The export still runs inside the job.
        }
        val kind = inputData.getString(SyncScheduler.KEY_KIND) ?: "scheduled"
        val backfill = inputData.getInt(SyncScheduler.KEY_BACKFILL_DAYS, 0).takeIf { it > 0 }
        // Each module's new problem with the server in its own notification.
        val outcome = withServerAlerts(applicationContext) { SyncRunner(applicationContext).run(kind, backfill) }
        return when {
            outcome.success -> Result.success()
            outcome.retry -> Result.retry()
            else -> Result.failure()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo()

    private fun foregroundInfo(): ForegroundInfo {
        val notification = notification()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun notification(): Notification {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Myself Manager",
                NotificationManager.IMPORTANCE_LOW,
            )
            channel.description = "Shows while the app syncs with the server."
            manager.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setContentTitle("Myself Manager")
            .setContentText("Syncing with the server")
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "health_sync"
        private const val NOTIFICATION_ID = 42
    }
}
