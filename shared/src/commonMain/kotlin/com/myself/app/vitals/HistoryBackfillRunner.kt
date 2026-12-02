package com.myself.app.vitals

import com.myself.app.backfill.BackfillCursor
import com.myself.app.backfill.BackfillCursorStore
import com.myself.app.backfill.DayUpload
import com.myself.app.backfill.HistoryBackfill
import com.myself.app.export.LisbonTime
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthPermissionException
import com.myself.app.health.healthGateway
import com.myself.app.modules.connectionProblemLine
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasCopies
import com.myself.app.modules.nasProblems
import com.myself.app.workout.simpleMessage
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
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.platform.length
import com.myself.app.platform.minusDays
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import com.myself.app.sync.SyncOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.time.Clock

/** Where the full-history backfill is, for a progress notification or screen. */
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
 * The full-history export: from the earliest health record through yesterday, one
 * Lisbon day per file, resuming from the cursor in `backfill-cursor.json`.
 *
 * The NAS folder is listed once per run. Days whose file is already there are not read
 * or uploaded again (yesterday and days still pending on this phone always are); they
 * are marked uploaded in the ledger and counted in the summary. If the listing fails,
 * every day is sent, as before, and the log says so.
 *
 * Android runs it inside `HistoryBackfillWorker` (a foreground WorkManager job, since
 * Health Connect throttles background reads). iOS runs it while the app is open and
 * picks up from the cursor next time. Part of Health's NAS side: nothing while Health is off.
 */
class HistoryBackfillRunner(context: PlatformContext) {
    private val switches = context.moduleSwitches()
    private val copies = context.nasCopies()
    private val problems = context.nasProblems()
    private val gateway: HealthGateway = healthGateway(context)
    private val settingsRepository = SettingsRepository(context)
    private val store = LocalHealthStore(context.filesPath)

    /** Runs or resumes the full-history backfill from the cursor. retry=true means "try again later". */
    suspend fun run(onProgress: suspend (HistoryProgress) -> Unit = {}): SyncOutcome = withContext(Dispatchers.IO) {
        val at = LisbonTime.format(Clock.System.now())
        try {
            runBackfill(at, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = sanitizeNasMessage(e.message)
            problems.set(VitalsModule.id, simpleMessage(message))
            store.appendLog(SyncLogEntry(at, KIND, false, message, module = VitalsModule.title))
            SyncOutcome(success = false, retry = false, message = message)
        }
    }

    private suspend fun runBackfill(at: String, onProgress: suspend (HistoryProgress) -> Unit): SyncOutcome {
        // Turned off since it was asked for: Health does not touch the NAS. The cursor waits.
        if (!switches.isOn(VitalsModule.id)) {
            return done(at, false, false, "Health is off. Turn it on in Settings → Modules to send its history.")
        }
        // Its copy on the NAS turned off since: nothing to show on its card, the cursor waits.
        if (!copies.isOn(VitalsModule.id)) {
            val message = "Health keeps no copy on the NAS. Turn it on in Health's settings to send its history."
            store.appendLog(SyncLogEntry(at, KIND, false, message, module = VitalsModule.title))
            return SyncOutcome(success = false, retry = false, message = message)
        }
        val settings = settingsRepository.get()
        if (!settings.isComplete) {
            return done(at, false, false, "NAS settings are incomplete. Open Settings and save the URL, username, password, and folder.", connection = true)
        }
        val baseUrl = try {
            normalizeNasBaseUrl(settings.baseUrl)
        } catch (e: IllegalArgumentException) {
            return done(at, false, false, e.message ?: "NAS URL is not valid.", connection = true)
        }
        if (!gateway.isAvailable()) {
            return done(
                at,
                false,
                false,
                storeUnavailableMessage(
                    gateway,
                    android = "Health Connect is not available. Install or update it, then allow past data.",
                ),
            )
        }
        if (!gateway.historyFeatureAvailable()) {
            return done(
                at,
                false,
                false,
                if (isIos) {
                    "${gateway.storeName} cannot read past data on this device."
                } else {
                    "This Health Connect version does not offer past-data reads, so history stays limited to about 30 days before the first permission grant."
                },
            )
        }
        if (!gateway.access().historyGranted) {
            return done(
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
                destinationFolder = settings.folder(HEALTH_FOLDER),
                deviceId = settings.deviceId,
                deviceName = settings.deviceName,
            )
        } catch (e: SynologyDeviceTokenRevoked) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            return done(at, false, false, e.message ?: "Synology device token revoked.", connection = true)
        } catch (e: SynologyTwoFactorRequired) {
            settingsRepository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            return done(at, false, false, e.message ?: "Synology needs a one-time code.", connection = true)
        } catch (e: SynologyOtpRejected) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            return done(at, false, false, e.message ?: "Synology rejected the one-time code.", connection = true)
        } catch (e: SynologyAuthFailed) {
            return done(at, false, false, e.message ?: "Synology login failed.", connection = true)
        } catch (e: SynologyUnreachable) {
            return done(at, false, true, e.message ?: "NAS unreachable", connection = true)
        } catch (e: SynologyException) {
            return done(at, false, false, sanitizeNasMessage(e.message))
        }
        return try {
            // Signed in: the phone is trusted again and the last error no longer applies.
            settingsRepository.updateSession(deviceId = session.deviceId, otpNeeded = false)
            store.clearError()
            problems.connectionWorks()
            val scan = try {
                gateway.findEarliest()
            } catch (e: HealthPermissionException) {
                return done(at, false, false, e.message ?: "Health Connect permission denied.")
            }
            val yesterday = LisbonTime.today().minusDays(1)
            val listing = checkNasFolder(session)
            val backfill = HistoryBackfill(
                cursors = object : BackfillCursorStore {
                    override fun load() = store.readBackfill()
                    override fun save(cursor: BackfillCursor) = store.writeBackfill(cursor)
                },
                readDay = { date, types -> gateway.readDay(date, Clock.System.now(), types) },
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
                nasNames = listing.names,
                pendingDays = store.pendingDates(),
                onAlreadyOnNas = { dates -> store.markOnNas(dates, at) },
                onProgress = { progress ->
                    onProgress(
                        HistoryProgress(
                            currentDate = progress.currentDate,
                            doneDays = progress.doneDays,
                            totalDays = progress.totalDays,
                            uploaded = progress.uploaded,
                            emptyDays = progress.emptyDays,
                            alreadyOnNas = progress.alreadyOnNas,
                        ),
                    )
                },
                allTypes = gateway.recordTypeNames.toSet(),
            )
            val result = backfill.run(scan, yesterday, at)
            val clean = sanitizeNasMessage(listOfNotNull(result.message, listing.note).joinToString(" "))
            val finishedClean = result.success && !result.retry && result.cursor.errorCount == 0
            when {
                finishedClean -> {
                    store.recordSuccess(at)
                    problems.worked(VitalsModule.id, at)
                }
                // Paused (out of reach, or Health Connect's limit): it carries on by itself.
                result.retry -> Unit
                else -> problems.set(VitalsModule.id, "Some days of your history aren't on the NAS. Run All history again.")
            }
            store.appendLog(SyncLogEntry(at, KIND, finishedClean, clean, module = VitalsModule.title))
            SyncOutcome(success = result.success && !result.retry, retry = result.retry, message = clean)
        } catch (e: SynologyDeviceTokenRevoked) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            done(at, false, false, e.message ?: "Synology device token revoked.", connection = true)
        } catch (e: SynologyTwoFactorRequired) {
            settingsRepository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            done(at, false, false, e.message ?: "Synology needs a one-time code.", connection = true)
        } catch (e: SynologyUnreachable) {
            done(at, false, true, e.message ?: "NAS unreachable", connection = true)
        } catch (e: SynologyException) {
            done(at, false, false, sanitizeNasMessage(e.message))
        } finally {
            session.close()
        }
    }

    private suspend fun uploadOne(session: NasUploadSession, name: String, bytes: ByteArray): DayUpload {
        val result = session.upload(NamedBytes(name, bytes))
        return DayUpload(success = result.success, transient = result.transient, error = result.error)
    }

    /**
     * Ends the run. A failed [connection] is the connection's problem as Health met it (and in the
     * sync status); any other failure is Health's own. Both are on its card on Home and in its settings.
     */
    private fun done(at: String, success: Boolean, retry: Boolean, message: String, connection: Boolean = false): SyncOutcome {
        val clean = sanitizeNasMessage(message)
        when {
            success -> {
                store.recordSuccess(at)
                problems.worked(VitalsModule.id, at)
            }
            connection -> {
                store.recordError(at, clean)
                if (settingsRepository.get().isComplete) problems.setConnection(VitalsModule.id, connectionProblemLine(clean))
            }
            else -> problems.set(VitalsModule.id, simpleMessage(clean))
        }
        store.appendLog(SyncLogEntry(at, KIND, success, clean, module = VitalsModule.title))
        return SyncOutcome(success, retry, clean)
    }

    private companion object {
        const val KIND = "history"
    }
}
