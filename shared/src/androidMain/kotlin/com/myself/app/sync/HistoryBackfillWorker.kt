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
import kotlinx.coroutines.CancellationException
import com.myself.app.R
import com.myself.app.backfill.BackfillCursor
import com.myself.app.backfill.BackfillCursorStore
import com.myself.app.backfill.BackfillProgress
import com.myself.app.backfill.DayUpload
import com.myself.app.backfill.HistoryBackfill
import com.myself.app.export.LisbonTime
import com.myself.app.health.HealthConnectGateway
import com.myself.app.health.HealthPermissionException
import com.myself.app.health.HealthPermissions
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasHttp
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyAuthFailed
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.SynologyDeviceTokenRevoked
import com.myself.app.nas.SynologyException
import com.myself.app.nas.SynologyOtpRejected
import com.myself.app.nas.SynologyTwoFactorRequired
import com.myself.app.nas.SynologyUnreachable
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.nas.sanitizeNasMessage
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import java.time.Instant

/**
 * Foreground history export. Health Connect throttles background reads, so
 * this job posts a progress notification and stays in the foreground while it
 * pages through records and uploads one Lisbon day at a time.
 */
class HistoryBackfillWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo = foreground(null)

    override suspend fun doWork(): Result {
        val store = LocalHealthStore(applicationContext.filesDir)
        val at = LisbonTime.format(Instant.now())
        try {
            setForeground(foreground(store.readBackfill()))
        } catch (_: Exception) {
            // The job still runs. Progress is kept in the cursor either way.
        }
        return try {
            val outcome = runBackfill(store, at)
            when {
                outcome.retry -> Result.retry()
                outcome.success -> Result.success()
                else -> Result.failure()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = sanitizeNasMessage(e.message)
            store.recordError(at, message)
            store.appendLog(SyncLogEntry(at, "history", false, message))
            Result.failure()
        }
    }

    private suspend fun runBackfill(store: LocalHealthStore, at: String): HistoryOutcome {
        val settingsRepository = SettingsRepository(applicationContext)
        val settings = settingsRepository.get()
        if (!settings.isComplete) {
            return done(store, at, false, false, "NAS settings are incomplete. Open Settings and save the URL, username, password, and folder.")
        }
        val baseUrl = try {
            normalizeNasBaseUrl(settings.baseUrl)
        } catch (e: IllegalArgumentException) {
            return done(store, at, false, false, e.message ?: "NAS URL is not valid.")
        }
        val gateway = HealthConnectGateway(applicationContext)
        if (!gateway.isAvailable()) {
            return done(store, at, false, false, "Health Connect is not available. Install or update it, then allow past data.")
        }
        if (!gateway.historyFeatureAvailable()) {
            return done(
                store,
                at,
                false,
                false,
                "This Health Connect version does not offer past-data reads, so history stays limited to about 30 days before the first permission grant.",
            )
        }
        val granted = gateway.grantedPermissions()
        if (HealthPermissions.historyPermission() !in granted) {
            return done(
                store,
                at,
                false,
                false,
                "Health Connect limits reads to about 30 days before the first permission grant. " +
                    "Allow past data for Myself, then run All history again.",
            )
        }
        val http = NasHttp.client(baseUrl, settings.trustSelfSigned)
        val client = SynologyClient(baseUrl, http)
        val session = try {
            client.openSession(
                username = settings.username,
                password = settings.password,
                destinationFolder = settings.healthFolder(),
                deviceId = settings.deviceId,
                deviceName = settings.deviceName,
            )
        } catch (e: SynologyDeviceTokenRevoked) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            return done(store, at, false, false, e.message ?: "Synology device token revoked.")
        } catch (e: SynologyTwoFactorRequired) {
            settingsRepository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            return done(store, at, false, false, e.message ?: "Synology needs a one-time code.")
        } catch (e: SynologyOtpRejected) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            return done(store, at, false, false, e.message ?: "Synology rejected the one-time code.")
        } catch (e: SynologyAuthFailed) {
            return done(store, at, false, false, e.message ?: "Synology login failed.")
        } catch (e: SynologyUnreachable) {
            return done(store, at, false, true, e.message ?: "NAS unreachable")
        } catch (e: SynologyException) {
            return done(store, at, false, false, sanitizeNasMessage(e.message))
        }
        return try {
            settingsRepository.updateSession(deviceId = session.deviceId, otpNeeded = false)
            val scan = try {
                gateway.findEarliest()
            } catch (e: HealthPermissionException) {
                return done(store, at, false, false, e.message ?: "Health Connect permission denied.")
            }
            val yesterday = LisbonTime.today().minusDays(1)
            val backfill = HistoryBackfill(
                cursors = object : BackfillCursorStore {
                    override fun load() = store.readBackfill()
                    override fun save(cursor: BackfillCursor) = store.writeBackfill(cursor)
                },
                readDay = { date, types -> gateway.readDay(date, Instant.now(), types) },
                upload = { name, bytes -> uploadOne(session, name, bytes) },
                onFileWritten = { date, body ->
                    store.writeDay(date, body)
                    store.markPending(date, at, null)
                },
                onUploaded = { date ->
                    val bytes = store.existingFile(date)?.length() ?: 0L
                    store.markUploaded(date, at, bytes)
                    store.deleteDayFile(date)
                },
                onDiscard = { date -> store.deleteDayFile(date) },
                onProgress = { progress -> publish(store, progress) },
                allTypes = HealthPermissions.recordTypes.map { it.first }.toSet(),
            )
            val result = backfill.run(scan, yesterday, at)
            val clean = sanitizeNasMessage(result.message)
            val finishedClean = result.success && !result.retry && result.cursor.errorCount == 0
            if (finishedClean) store.recordSuccess(at) else store.recordError(at, clean)
            store.appendLog(SyncLogEntry(at, "history", finishedClean, clean))
            HistoryOutcome(success = result.success && !result.retry, retry = result.retry)
        } catch (e: SynologyDeviceTokenRevoked) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            done(store, at, false, false, e.message ?: "Synology device token revoked.")
        } catch (e: SynologyTwoFactorRequired) {
            settingsRepository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            done(store, at, false, false, e.message ?: "Synology needs a one-time code.")
        } catch (e: SynologyUnreachable) {
            done(store, at, false, true, e.message ?: "NAS unreachable")
        } catch (e: SynologyException) {
            done(store, at, false, false, sanitizeNasMessage(e.message))
        } finally {
            session.close()
        }
    }

    private fun uploadOne(session: NasUploadSession, name: String, bytes: ByteArray): DayUpload {
        val result = session.upload(NamedBytes(name, bytes))
        return DayUpload(success = result.success, transient = result.transient, error = result.error)
    }

    private suspend fun publish(store: LocalHealthStore, progress: BackfillProgress) {
        setProgress(
            workDataOf(
                SyncScheduler.KEY_PHASE to progress.phase,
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

    private fun done(
        store: LocalHealthStore,
        at: String,
        success: Boolean,
        retry: Boolean,
        message: String,
    ): HistoryOutcome {
        val clean = sanitizeNasMessage(message)
        if (success) store.recordSuccess(at) else store.recordError(at, clean)
        store.appendLog(SyncLogEntry(at, "history", success, clean))
        return HistoryOutcome(success, retry)
    }

    private fun foreground(cursor: BackfillCursor?, progress: BackfillProgress? = null): ForegroundInfo {
        val doneDays = progress?.doneDays ?: cursor?.doneDays ?: 0
        val total = progress?.totalDays ?: cursor?.totalDays ?: 0
        val uploaded = progress?.uploaded ?: cursor?.uploaded ?: 0
        val current = progress?.currentDate ?: cursor?.currentDate
        val text = when {
            current != null && total > 0 -> "$current · $doneDays de $total dias · $uploaded enviados"
            total > 0 -> "$doneDays de $total dias · $uploaded enviados"
            else -> "À procura do registo mais antigo"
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
            channel.description = "Aparece enquanto o histórico de saúde vai para o NAS."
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

    private data class HistoryOutcome(val success: Boolean, val retry: Boolean)

    companion object {
        private const val CHANNEL_ID = "health_sync"
        private const val NOTIFICATION_ID = 43
    }
}
