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
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.Notifier
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.filesPath
import com.myself.app.settings.SettingsRepository
import com.myself.app.shared.R
import com.myself.app.store.LocalHealthStore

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
        val before = alertNow()
        val outcome = SyncRunner(applicationContext).run(kind, backfill)
        val after = alertNow()
        if (shouldNotifyNas(before, after) && ReminderPrefs.nasEnabled(applicationContext)) {
            Notifier.show(
                applicationContext,
                NAS_ALERT_ID,
                "O NAS precisa de ti",
                "$after Abre Definições para resolver.",
                openWorkout = false,
                channel = NoticeChannel.NAS,
            )
        }
        return when {
            outcome.success -> Result.success()
            outcome.retry -> Result.retry()
            else -> Result.failure()
        }
    }

    private fun alertNow(): String? = runCatching {
        val settings = SettingsRepository(applicationContext).get()
        nasAlert(settings.isComplete, LocalHealthStore(applicationContext.filesPath).snapshot().lastError, settings.otpNeeded)
    }.getOrNull()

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
                "Myself",
                NotificationManager.IMPORTANCE_LOW,
            )
            channel.description = "Aparece enquanto os dados de saúde vão para o NAS."
            manager.createNotificationChannel(channel)
        }
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setContentTitle("Myself")
            .setContentText("A enviar o dia de saúde para o NAS")
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "health_sync"
        private const val NOTIFICATION_ID = 42
        private const val NAS_ALERT_ID = 24
    }
}
