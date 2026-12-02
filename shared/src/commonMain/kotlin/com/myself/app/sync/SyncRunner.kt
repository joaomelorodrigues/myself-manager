package com.myself.app.sync

import com.myself.app.export.LisbonTime
import com.myself.app.modules.ModuleNas
import com.myself.app.modules.modulesOn
import com.myself.app.nas.NasHttp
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
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

data class SyncOutcome(
    val success: Boolean,
    val retry: Boolean,
    val message: String,
    /** The module already wrote this run's line in the sync log (Health, with the days it sent). */
    val logged: Boolean = false,
)

/**
 * One sync with the NAS, for the platform schedulers: each module that is on does its part
 * ([ModuleNas.sync]) and the parts are told as one. A module that writes its own line in the log
 * does so; otherwise the run gets one here, so "Sync now" always shows what happened.
 */
class SyncRunner(
    context: PlatformContext,
    private val parts: () -> List<ModuleNas> = { context.modulesOn().mapNotNull { it.nas } },
    private val store: LocalHealthStore = LocalHealthStore(context.filesPath),
) {
    private val appContext = context.appContext

    suspend fun run(kind: String, backfillDays: Int?): SyncOutcome = withContext(Dispatchers.IO) {
        val outcomes = parts().mapNotNull { part ->
            try {
                part.sync(appContext, kind, backfillDays)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SyncOutcome(success = false, retry = false, message = sanitizeNasMessage(e.message))
            }
        }
        val outcome = mergeSyncOutcomes(outcomes)
        if (!outcome.logged) {
            val at = LisbonTime.format(Clock.System.now())
            if (outcome.success) store.recordSuccess(at) else store.recordError(at, outcome.message)
            store.appendLog(SyncLogEntry(at, kind, outcome.success, outcome.message))
        }
        outcome
    }
}

/**
 * The modules' parts of one sync as one: it worked when every part did, is tried again when a part
 * asks for it, and tells the logged part (the one with the days it sent) first.
 */
internal fun mergeSyncOutcomes(outcomes: List<SyncOutcome>): SyncOutcome {
    if (outcomes.isEmpty()) return SyncOutcome(success = true, retry = false, message = NOTHING_TO_SYNC)
    val ordered = outcomes.sortedByDescending { it.logged }
    val success = outcomes.all { it.success }
    return SyncOutcome(
        success = success,
        retry = !success && outcomes.any { it.retry },
        message = ordered.joinToString(" ") { it.message.trim() }.trim(),
        logged = outcomes.any { it.logged },
    )
}

internal const val NOTHING_TO_SYNC = "Nothing to sync."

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

internal fun SettingsRepository.asProfile(): NasProfile {
    val repository = this
    return object : NasProfile {
        override fun get(): NasSettings = repository.get()
        override fun updateSession(deviceId: String?, otpNeeded: Boolean) =
            repository.updateSession(deviceId, otpNeeded)
    }
}

internal fun defaultNasClient(baseUrl: String, trustSelfSigned: Boolean): SynologyClient =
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
