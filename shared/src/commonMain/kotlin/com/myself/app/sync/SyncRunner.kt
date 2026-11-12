package com.myself.app.sync

import com.myself.app.export.LisbonTime
import com.myself.app.export.datesForRun
import com.myself.app.export.encode
import com.myself.app.export.hasRecords
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthPermissionException
import com.myself.app.health.healthGateway
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasHttp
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
import com.myself.app.platform.appContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.platform.length
import com.myself.app.platform.readBytes
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import com.myself.app.treino.uploadPendingTreinos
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
    private val gateway: HealthGateway = healthGateway(context),
    private val settingsRepository: SettingsRepository = SettingsRepository(context),
    private val store: LocalHealthStore = LocalHealthStore(context.filesPath),
) {
    private val appContext = context.appContext

    suspend fun run(kind: String, backfillDays: Int?): SyncOutcome = withContext(Dispatchers.IO) {
        val now = Clock.System.now()
        val at = LisbonTime.format(now)
        val outcome = try {
            execute(kind, backfillDays, now, at)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = sanitizeNasMessage(e.message)
            store.recordError(at, message)
            store.appendLog(SyncLogEntry(at, kind, false, message))
            SyncOutcome(success = false, retry = false, message = message)
        }
        val sent = try {
            uploadPendingTreinos(appContext)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
        if (sent == 0) outcome else outcome.copy(message = outcome.message.trim() + " Treinos enviados: $sent.")
    }

    private suspend fun execute(
        kind: String,
        backfillDays: Int?,
        now: Instant,
        at: String,
    ): SyncOutcome {
        val settings = settingsRepository.get()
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
        val dates = datesForRun(today, store.pendingDates(), backfillDays)
        val files = mutableListOf<Pair<LocalDate, Path>>()
        val readFailures = mutableListOf<String>()
        var sawRead = false
        var skippedEmpty = 0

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
            val message = when {
                readFailures.isNotEmpty() ->
                    "No file uploaded. ${readFailures.joinToString("; ")}" +
                        if (skippedEmpty > 0) " Skipped $skippedEmpty empty days." else ""
                skippedEmpty > 0 -> "Skipped $skippedEmpty empty days."
                else -> "Nothing to upload."
            }
            return finish(kind, at, success = readFailures.isEmpty(), retry = false, message = message)
        }

        val batch = try {
            val http = NasHttp.client(baseUrl, settings.trustSelfSigned)
            SynologyClient(baseUrl, http).uploadAll(
                username = settings.username,
                password = settings.password,
                destinationFolder = settings.healthFolder(),
                files = files.map { (_, file) -> NamedBytes(file.name, file.readBytes()) },
                deviceId = settings.deviceId,
                deviceName = settings.deviceName,
            )
        } catch (e: SynologyDeviceTokenRevoked) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            val message = e.message ?: "Synology device token revoked."
            rememberQueued(files, at, message)
            return finish(kind, at, false, false, message, queued = files.map { it.first.toString() })
        } catch (e: SynologyTwoFactorRequired) {
            settingsRepository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            val message = e.message ?: "Synology needs a one-time code."
            rememberQueued(files, at, message)
            return finish(kind, at, false, false, message, queued = files.map { it.first.toString() })
        } catch (e: SynologyOtpRejected) {
            settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            val message = e.message ?: "Synology rejected the one-time code."
            rememberQueued(files, at, message)
            return finish(kind, at, false, false, message, queued = files.map { it.first.toString() })
        } catch (e: SynologyAuthFailed) {
            rememberQueued(files, at, e.message ?: "Synology login failed")
            return finish(kind, at, false, false, e.message ?: "Synology login failed", queued = files.map { it.first.toString() })
        } catch (e: SynologyUnreachable) {
            val message = e.message ?: "NAS unreachable"
            rememberQueued(files, at, message)
            return finish(kind, at, false, true, message, queued = files.map { it.first.toString() })
        } catch (e: SynologyException) {
            val message = sanitizeNasMessage(e.message)
            rememberQueued(files, at, message)
            return finish(kind, at, false, false, message, queued = files.map { it.first.toString() })
        }

        when (batch.stopped) {
            is SynologyDeviceTokenRevoked ->
                settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            is SynologyTwoFactorRequired ->
                settingsRepository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
            is SynologyOtpRejected ->
                settingsRepository.updateSession(deviceId = null, otpNeeded = true)
            else -> settingsRepository.updateSession(deviceId = batch.deviceId, otpNeeded = false)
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
            if (isEmpty()) append("Sync finished.")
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

/**
 * Login and logout. When [otpCode] is set, DSM is asked to remember this phone
 * (`enable_device_token=yes`, device name from settings) and the returned `did`
 * is stored encrypted. Later calls omit the code and send `device_id`.
 */
suspend fun signInToNas(context: PlatformContext, otpCode: String?): NasSignIn {
    val repository = SettingsRepository(context)
    val settings = repository.get()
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
        val http = NasHttp.client(baseUrl, settings.trustSelfSigned)
        val issued = SynologyClient(baseUrl, http).testConnection(
            username = settings.username,
            password = settings.password,
            deviceId = deviceId,
            otpCode = otp,
            deviceName = settings.deviceName,
        )
        if (otp != null && issued.isNullOrBlank()) {
            repository.updateSession(deviceId = null, otpNeeded = true)
            NasSignIn.Failed(
                "Signed in, but the NAS did not return a device id. " +
                    "Background sync would ask for a one-time code again. Enter the code once more.",
            )
        } else {
            repository.updateSession(deviceId = issued, otpNeeded = false)
            val message = if (!issued.isNullOrBlank()) {
                "Connected to ${settings.baseUrl.trim()} as ${settings.username}. " +
                    "This phone is trusted, so later syncs will not ask for a code."
            } else {
                "Connected to ${settings.baseUrl.trim()} and signed in as ${settings.username}."
            }
            NasSignIn.Success(message)
        }
    } catch (e: SynologyDeviceTokenRevoked) {
        repository.updateSession(deviceId = null, otpNeeded = true)
        NasSignIn.OtpRequired(e.message ?: "Synology device token revoked.", revoked = true)
    } catch (e: SynologyOtpRejected) {
        repository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
        NasSignIn.OtpRequired(e.message ?: "Synology rejected that one-time code.", revoked = false)
    } catch (e: SynologyTwoFactorRequired) {
        repository.updateSession(deviceId = settings.deviceId, otpNeeded = true)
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

