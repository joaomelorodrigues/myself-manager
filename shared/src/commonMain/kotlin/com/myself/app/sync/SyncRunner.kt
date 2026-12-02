package com.myself.app.sync

import com.myself.app.backfill.alreadyOnNasNote
import com.myself.app.backfill.splitByNas
import com.myself.app.export.LisbonTime
import com.myself.app.export.datesForRun
import com.myself.app.export.encode
import com.myself.app.export.hasRecords
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthPermissionException
import com.myself.app.health.healthGateway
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
import com.myself.app.nas.uploadEach
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.platform.length
import com.myself.app.platform.readBytes
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import com.myself.app.workout.uploadPendingWorkouts
import com.myself.app.watch.WatchLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import okio.Path
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlin.time.Instant

data class SyncOutcome(
    val success: Boolean,
    val retry: Boolean,
    val message: String,
)

class SyncRunner(
    context: PlatformContext,
    gateway: HealthGateway = healthGateway(context),
    settingsRepository: SettingsRepository = SettingsRepository(context),
    store: LocalHealthStore = LocalHealthStore(context.filesPath),
) {
    private val appContext = context.appContext
    private val health = HealthSync(gateway, settingsRepository.asProfile(), store)

    suspend fun run(kind: String, backfillDays: Int?): SyncOutcome = withContext(Dispatchers.IO) {
        val outcome = health.run(kind, backfillDays, Clock.System.now())
        val sent = try {
            uploadPendingWorkouts(appContext)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
        // The watch's copy of the plan follows the calendar (week, suggestion), even with the app closed.
        WatchLink.planChanged(appContext)
        if (sent == 0) outcome else outcome.copy(message = outcome.message.trim() + " Workouts uploaded: $sent.")
    }
}

/**
 * One health sync: read the Lisbon days for this run, write them to the queue, upload
 * them, and keep the ledger, the last success or error, and the log up to date.
 * [SyncRunner] wraps it for the platform schedulers; tests drive it directly.
 */
internal class HealthSync(
    private val gateway: HealthGateway,
    private val profile: NasProfile,
    private val store: LocalHealthStore,
    private val client: (baseUrl: String, trustSelfSigned: Boolean) -> SynologyClient = ::defaultNasClient,
) {
    suspend fun run(kind: String, backfillDays: Int?, now: Instant): SyncOutcome {
        val at = LisbonTime.format(now)
        return try {
            execute(kind, backfillDays, now, at)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = sanitizeNasMessage(e.message)
            store.recordError(at, message)
            store.appendLog(SyncLogEntry(at, kind, false, message))
            SyncOutcome(success = false, retry = false, message = message)
        }
    }

    private suspend fun execute(
        kind: String,
        backfillDays: Int?,
        now: Instant,
        at: String,
    ): SyncOutcome {
        val settings = profile.get()
        if (!settings.isComplete) {
            return finish(
                kind, at, success = false, retry = false,
                message = "NAS settings are incomplete. Open Settings and save the URL, username, password, and folder.",
            )
        }
        val baseUrl = try {
            normalizeNasBaseUrl(settings.baseUrl)
        } catch (e: IllegalArgumentException) {
            return finish(kind, at, false, false, e.message ?: "NAS URL is not valid.")
        }
        if (!gateway.isAvailable()) {
            return finish(kind, at, false, false, storeUnavailableMessage(gateway))
        }

        val today = LisbonTime.today(now)
        val pending = store.pendingDates()
        val dates = datesForRun(today, pending, backfillDays)
        // A backfill lists the NAS folder once before reading anything, so days that are
        // already there are not read or sent again. Regular runs (today, yesterday and
        // pending days) skip this: those are the days that may have changed.
        val nas = if (backfillDays != null) lookAtNas(settings, baseUrl) else null
        try {
            val split = splitByNas(dates, nas?.check?.names, today, pending)
            store.markOnNas(split.onNas, at)
            return readAndUpload(kind, backfillDays, now, at, settings, baseUrl, split.toRead, split.onNas.size, nas)
        } finally {
            nas?.session?.close()
        }
    }

    private suspend fun readAndUpload(
        kind: String,
        backfillDays: Int?,
        now: Instant,
        at: String,
        settings: NasSettings,
        baseUrl: String,
        dates: List<LocalDate>,
        onNas: Int,
        nas: BackfillNas?,
    ): SyncOutcome {
        val files = mutableListOf<Pair<LocalDate, Path>>()
        val readFailures = mutableListOf<String>()
        var sawRead = false
        var skippedEmpty = 0
        val onNasNote = if (onNas > 0) alreadyOnNasNote(onNas) else null
        val listingNote = nas?.check?.note

        for (date in dates) {
            try {
                val document = gateway.readDay(date, now)
                if (backfillDays != null && !document.records.hasRecords()) {
                    skippedEmpty += 1
                    continue
                }
                val file = store.writeDay(date, document.encode())
                store.markPending(date, at, null)
                files += date to file
                sawRead = true
                if (document.readErrors.isNotEmpty()) {
                    readFailures += "$date (${document.readErrors.joinToString { it.type }})"
                }
            } catch (e: HealthPermissionException) {
                if (e.blocksSync && !sawRead) {
                    return finish(kind, at, false, false, e.message ?: "Health Connect permission denied.")
                }
                val message = e.message ?: "Could not read $date"
                store.markReadFailed(date, at, message)
                readFailures += "$date: $message"
            } catch (e: Exception) {
                val existing = store.existingFile(date)
                val message = sanitizeNasMessage(e.message)
                if (existing != null) {
                    store.markPending(date, at, message)
                    files += date to existing
                } else {
                    store.markReadFailed(date, at, message)
                    readFailures += "$date: $message"
                }
            }
        }

        if (files.isEmpty()) {
            // The backfill could not sign in to look at the NAS: report that, as an upload would.
            nas?.loginFailure?.let { return nasFailed(kind, at, settings, it, files) }
            val message = when {
                readFailures.isNotEmpty() ->
                    "No file uploaded. ${readFailures.joinToString("; ")}" +
                        if (skippedEmpty > 0) " Skipped $skippedEmpty empty days." else ""
                skippedEmpty > 0 -> "Skipped $skippedEmpty empty days."
                else -> "Nothing to upload."
            }
            return finish(
                kind,
                at,
                success = readFailures.isEmpty(),
                retry = false,
                message = listOfNotNull(message, onNasNote, listingNote).joinToString(" "),
            )
        }

        val batch = try {
            // The backfill already tried to sign in. Do not try again after a failure:
            // a second wrong password counts towards DSM's auto-block.
            nas?.loginFailure?.let { throw it }
            val named = files.map { (_, file) -> NamedBytes(file.name, file.readBytes()) }
            nas?.session?.uploadEach(named) ?: nasClient(settings, baseUrl).uploadAll(
                username = settings.username,
                password = settings.password,
                destinationFolder = settings.healthFolder(),
                files = named,
                deviceId = settings.deviceId,
                deviceName = settings.deviceName,
            )
        } catch (e: SynologyException) {
            return nasFailed(kind, at, settings, e, files)
        }

        when (batch.stopped) {
            is SynologyDeviceTokenRevoked ->
                profile.updateSession(deviceId = null, otpNeeded = true)
            is SynologyTwoFactorRequired ->
                profile.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            is SynologyOtpRejected ->
                profile.updateSession(deviceId = null, otpNeeded = true)
            else -> signedIn(batch.deviceId)
        }

        val byName = batch.results.associateBy { it.fileName }
        val uploaded = mutableListOf<String>()
        val queued = mutableListOf<String>()
        var sawTransient = false
        for ((date, file) in files) {
            val result = byName[file.name]
            when {
                result?.success == true -> {
                    val bytes = file.length()
                    store.markUploaded(date, at, bytes)
                    store.deleteDayFile(date)
                    uploaded += date.toString()
                }
                result != null -> {
                    val error = result.error ?: batch.stopped?.message ?: "Upload failed"
                    store.markPending(date, at, error)
                    queued += date.toString()
                    if (result.transient) sawTransient = true
                }
                else -> {
                    val error = batch.stopped?.message ?: "Upload did not finish. The file is still on this phone."
                    store.markPending(date, at, error)
                    queued += date.toString()
                    sawTransient = batch.stopped is SynologyUnreachable || batch.stopped == null
                }
            }
        }
        if (batch.stopped is SynologyTwoFactorRequired || batch.stopped is SynologyAuthFailed) {
            sawTransient = false
        } else if (batch.stopped is SynologyUnreachable) {
            sawTransient = true
        }

        val message = buildString {
            if (uploaded.isNotEmpty()) append("Uploaded ${uploaded.size}: ${uploaded.joinToString(", ")}. ")
            if (queued.isNotEmpty()) {
                append("Kept ${queued.size} on this phone to retry: ${queued.joinToString(", ")}. ")
                batch.stopped?.message?.let { append(it).append(' ') }
                    ?: batch.results.firstOrNull { !it.success }?.error?.let { append(it).append(' ') }
            }
            if (readFailures.isNotEmpty()) append("Read notes: ${readFailures.joinToString("; ")}.")
            if (skippedEmpty > 0) append("Skipped $skippedEmpty empty days. ")
            onNasNote?.let { append(it).append(' ') }
            if (isEmpty()) append("Sync finished.")
            // Last, because a DSM body in it hides the rest of the line in the log.
            listingNote?.let { append(' ').append(it) }
        }.trim()

        val success = queued.isEmpty()
        val outcome = finish(
            kind,
            at,
            success,
            retry = !success && sawTransient,
            message,
            uploaded,
            queued,
        )
        if (success && readFailures.isNotEmpty()) {
            store.recordError(
                at,
                "Uploaded, with some Health Connect types missing: ${readFailures.joinToString("; ")}",
            )
        }
        return outcome
    }

    /** One login for the whole backfill: list the folder, then upload with the same session. */
    private class BackfillNas(
        val session: NasUploadSession?,
        val check: NasFolderCheck?,
        val loginFailure: SynologyException?,
    )

    private suspend fun lookAtNas(settings: NasSettings, baseUrl: String): BackfillNas {
        val session = try {
            nasClient(settings, baseUrl).openSession(
                username = settings.username,
                password = settings.password,
                destinationFolder = settings.healthFolder(),
                deviceId = settings.deviceId,
                deviceName = settings.deviceName,
            )
        } catch (e: SynologyException) {
            // Read every day and keep the files, as before; the upload step reports this.
            return BackfillNas(session = null, check = null, loginFailure = e)
        }
        return try {
            signedIn(session.deviceId)
            BackfillNas(session, checkNasFolder(session), loginFailure = null)
        } catch (e: Throwable) {
            session.close()
            throw e
        }
    }

    /** A NAS login worked: the phone is trusted, no code is needed, and the old error is gone. */
    private fun signedIn(deviceId: String?) {
        profile.updateSession(deviceId = deviceId, otpNeeded = false)
        store.clearError()
    }

    /** The login or upload failed before any file was sent: keep every file and say why. */
    private fun nasFailed(
        kind: String,
        at: String,
        settings: NasSettings,
        e: SynologyException,
        files: List<Pair<LocalDate, Path>>,
    ): SyncOutcome {
        val message = when (e) {
            is SynologyDeviceTokenRevoked -> {
                profile.updateSession(deviceId = null, otpNeeded = true)
                e.message ?: "Synology device token revoked."
            }
            is SynologyTwoFactorRequired -> {
                profile.updateSession(deviceId = settings.deviceId, otpNeeded = true)
                e.message ?: "Synology needs a one-time code."
            }
            is SynologyOtpRejected -> {
                profile.updateSession(deviceId = null, otpNeeded = true)
                e.message ?: "Synology rejected the one-time code."
            }
            is SynologyAuthFailed -> e.message ?: "Synology login failed"
            is SynologyUnreachable -> e.message ?: "NAS unreachable"
            else -> sanitizeNasMessage(e.message)
        }
        rememberQueued(files, at, message)
        return finish(
            kind,
            at,
            success = false,
            retry = e is SynologyUnreachable,
            message = message,
            queued = files.map { it.first.toString() },
        )
    }

    private fun nasClient(settings: NasSettings, baseUrl: String): SynologyClient =
        client(baseUrl, settings.trustSelfSigned)

    private fun rememberQueued(files: List<Pair<LocalDate, Path>>, at: String, error: String) {
        for ((date, _) in files) {
            store.markPending(date, at, error)
        }
    }

    private fun finish(
        kind: String,
        at: String,
        success: Boolean,
        retry: Boolean,
        message: String,
        uploaded: List<String> = emptyList(),
        queued: List<String> = emptyList(),
    ): SyncOutcome {
        val clean = sanitizeNasMessage(message)
        if (success) store.recordSuccess(at) else store.recordError(at, clean)
        store.appendLog(
            SyncLogEntry(
                at = at,
                kind = kind,
                success = success,
                message = clean,
                uploaded = uploaded,
                queued = queued,
            ),
        )
        return SyncOutcome(success, retry, clean)
    }
}

sealed class NasSignIn {
    data class Success(val message: String) : NasSignIn()
    data class OtpRequired(val message: String, val revoked: Boolean) : NasSignIn()
    data class Failed(val message: String, val unreachable: Boolean = false) : NasSignIn()
}

/** What a sync or sign-in reads from and writes to the saved NAS profile ([SettingsRepository] in the app). */
interface NasProfile {
    fun get(): NasSettings
    fun updateSession(deviceId: String?, otpNeeded: Boolean)
}

private fun SettingsRepository.asProfile(): NasProfile {
    val repository = this
    return object : NasProfile {
        override fun get(): NasSettings = repository.get()
        override fun updateSession(deviceId: String?, otpNeeded: Boolean) =
            repository.updateSession(deviceId, otpNeeded)
    }
}

private fun defaultNasClient(baseUrl: String, trustSelfSigned: Boolean): SynologyClient =
    SynologyClient(baseUrl, NasHttp.client(baseUrl, trustSelfSigned))

/**
 * Login and logout. When [otpCode] is set, DSM is asked to remember this phone
 * (`enable_device_token=yes`, device name from settings) and the returned `did`
 * is stored encrypted. Later calls omit the code and send `device_id`.
 *
 * A successful sign-in clears the one-time-code flag and the last sync error, so
 * Settings and the home alert stop showing a NAS failure that is now fixed.
 */
suspend fun signInToNas(context: PlatformContext, otpCode: String?): NasSignIn =
    signInToNas(
        profile = SettingsRepository(context).asProfile(),
        store = LocalHealthStore(context.filesPath),
        otpCode = otpCode,
    )

internal suspend fun signInToNas(
    profile: NasProfile,
    store: LocalHealthStore,
    otpCode: String?,
    client: (baseUrl: String, trustSelfSigned: Boolean) -> SynologyClient = ::defaultNasClient,
): NasSignIn {
    val settings = profile.get()
    if (!settings.isComplete) {
        return NasSignIn.Failed("Save the NAS URL, username, password, and folder first.")
    }
    val baseUrl = try {
        normalizeNasBaseUrl(settings.baseUrl)
    } catch (e: IllegalArgumentException) {
        return NasSignIn.Failed(e.message ?: "NAS URL is not valid.")
    }
    val otp = otpCode?.trim()?.takeIf { it.isNotEmpty() }
    val deviceId = if (otp == null) settings.deviceId else null
    return try {
        val issued = client(baseUrl, settings.trustSelfSigned).testConnection(
            username = settings.username,
            password = settings.password,
            deviceId = deviceId,
            otpCode = otp,
            deviceName = settings.deviceName,
        )
        if (otp != null && issued.isNullOrBlank()) {
            profile.updateSession(deviceId = null, otpNeeded = true)
            NasSignIn.Failed(
                "Signed in, but the NAS did not return a device id. " +
                    "Background sync would ask for a one-time code again. Enter the code once more.",
            )
        } else {
            profile.updateSession(deviceId = issued, otpNeeded = false)
            store.clearError()
            val message = if (!issued.isNullOrBlank()) {
                "Connected to ${settings.baseUrl.trim()} as ${settings.username}. " +
                    "This phone is trusted, so later syncs will not ask for a code."
            } else {
                "Connected to ${settings.baseUrl.trim()} and signed in as ${settings.username}."
            }
            NasSignIn.Success(message)
        }
    } catch (e: SynologyDeviceTokenRevoked) {
        profile.updateSession(deviceId = null, otpNeeded = true)
        NasSignIn.OtpRequired(e.message ?: "Synology device token revoked.", revoked = true)
    } catch (e: SynologyOtpRejected) {
        profile.updateSession(deviceId = settings.deviceId, otpNeeded = true)
        NasSignIn.OtpRequired(e.message ?: "Synology rejected that one-time code.", revoked = false)
    } catch (e: SynologyTwoFactorRequired) {
        profile.updateSession(deviceId = settings.deviceId, otpNeeded = true)
        NasSignIn.OtpRequired(e.message ?: "Synology needs a one-time code.", revoked = false)
    } catch (e: SynologyUnreachable) {
        NasSignIn.Failed(e.message ?: "NAS unreachable", unreachable = true)
    } catch (e: SynologyException) {
        NasSignIn.Failed(sanitizeNasMessage(e.message))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        NasSignIn.Failed(sanitizeNasMessage(e.message))
    }
}

/**
 * Why a sync cannot read health data. The Android text is unchanged; on iOS it names
 * Apple Health. Both still contain "not available", which the alerts look for.
 */
internal fun storeUnavailableMessage(gateway: HealthGateway, android: String = HEALTH_CONNECT_MISSING): String =
    if (isIos) "${gateway.storeName} is not available on this device." else android

private const val HEALTH_CONNECT_MISSING =
    "Health Connect is not available. Install or update it, then in Samsung Health turn on Settings → Health Connect sync."
