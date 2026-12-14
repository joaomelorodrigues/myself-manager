package com.myself.app.sync

import com.myself.app.export.LisbonTime
import com.myself.app.modules.ModuleSync
import com.myself.app.modules.modulesOn
import com.myself.app.modules.NasProblems
import com.myself.app.modules.nasCopies
import com.myself.app.modules.connectionWorks
import com.myself.app.nas.SynologyAuthFailed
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

/** A module's part in a sync: its name for the log, what it does (with the NAS or the server), and its id. */
class SyncPart(val module: String, val sync: ModuleSync, val id: String = module)

/**
 * One sync, for the platform schedulers: each module that is on and keeps its data on the Myself
 * Server, or a copy on the NAS, does its part ([ModuleSync.sync]) and the parts are told as one to
 * the scheduler. With [only] (a module's id) it is that module's "Send now" ([ModuleSync.sendNow])
 * and nothing else.
 * Each part has its line in the log, named after its module: Health writes its own (with the days
 * it sent), the runner writes the others'. What failed, for the module's own reasons or the
 * connection's, is on its card on Home and in its settings ([NasProblems]).
 */
class SyncRunner(
    context: PlatformContext,
    private val only: String? = null,
    private val parts: () -> List<SyncPart> = {
        val copies = context.nasCopies()
        context.modulesOn()
            .filter { only == null || it.id == only }
            .mapNotNull { module ->
                val part: ModuleSync? = module.server ?: module.nas?.takeIf { copies.isOn(module.id) }
                part?.let { SyncPart(module.title, it, module.id) }
            }
    },
    private val store: LocalHealthStore = LocalHealthStore(context.filesPath),
) {
    private val appContext = context.appContext

    suspend fun run(kind: String, backfillDays: Int?): SyncOutcome = withContext(Dispatchers.IO) {
        val ran = parts()
        val outcomes = ran.mapNotNull { part ->
            val outcome = try {
                if (only != null) part.sync.sendNow(appContext) else part.sync.sync(appContext, kind, backfillDays)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SyncOutcome(success = false, retry = false, message = sanitizeNasMessage(e.message))
            }
            outcome?.let { part.module to it }
        }
        val at = LisbonTime.format(Clock.System.now())
        val unlogged = outcomes.filterNot { it.second.logged }
        for ((module, outcome) in unlogged) {
            store.appendLog(SyncLogEntry(at, kind, outcome.success, outcome.message.trim(), module = module))
        }
        if (outcomes.isEmpty()) {
            // A module's "Send now" with nothing new is still its line.
            val module = ran.singleOrNull()?.module.takeIf { only != null }
            store.appendLog(SyncLogEntry(at, kind, true, if (module != null) NOTHING_NEW else NOTHING_TO_SYNC, module = module))
            if (module != null) return@withContext SyncOutcome(success = true, retry = false, message = NOTHING_NEW)
        }
        val outcome = mergeSyncOutcomes(outcomes.map { it.second })
        // With no part that keeps the status (Health off), a run that worked is the last success.
        if (unlogged.isNotEmpty() && !outcome.logged && outcome.success) store.recordSuccess(at)
        outcome
    }
}

/**
 * The modules' parts of one sync as one, for the scheduler: it worked when every part did, is
 * tried again when a part asks for it, and tells the logged part (the one with the days it sent)
 * first.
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

/**
 * A failure of the connection itself (sign-in, one-time code, out of reach), the same for every
 * module: each module that met it shows it as the connection's. Anything else the NAS refuses (a
 * folder, a file) is the module's own.
 */
fun SynologyException.isConnectionProblem(): Boolean =
    this is SynologyTwoFactorRequired || this is SynologyOtpRejected || this is SynologyAuthFailed || this is SynologyUnreachable

/**
 * Keeps a failed connection in the sync status (for the "The NAS needs you" notice), and asks for
 * a one-time code when DSM wants one, as a sync does.
 */
internal fun recordConnectionFailure(profile: NasProfile, store: LocalHealthStore, deviceId: String?, e: SynologyException) {
    when (e) {
        is SynologyDeviceTokenRevoked, is SynologyOtpRejected -> profile.updateSession(deviceId = null, otpNeeded = true)
        is SynologyTwoFactorRequired -> profile.updateSession(deviceId = deviceId, otpNeeded = true)
        else -> Unit
    }
    store.recordError(LisbonTime.format(Clock.System.now()), sanitizeNasMessage(e.message))
}

const val NOTHING_TO_SYNC = "Nothing to sync."

/** A module's "Send now" that found nothing to send. */
const val NOTHING_NEW = "Nothing new to send."

sealed class NasSignIn {
    data class Success(val message: String) : NasSignIn()
    data class OtpRequired(val message: String, val revoked: Boolean) : NasSignIn()
    data class Failed(val message: String, val unreachable: Boolean = false) : NasSignIn()
}

/** What a sync or sign-in reads from and writes to a module's saved NAS ([SettingsRepository] in the app). */
interface NasProfile {
    fun get(): NasSettings
    fun updateSession(deviceId: String?, otpNeeded: Boolean)
}

fun SettingsRepository.asProfile(): NasProfile {
    val repository = this
    return object : NasProfile {
        override fun get(): NasSettings = repository.get()
        override fun updateSession(deviceId: String?, otpNeeded: Boolean) =
            repository.updateSession(deviceId, otpNeeded)
    }
}

fun defaultNasClient(baseUrl: String, trustSelfSigned: Boolean): SynologyClient =
    SynologyClient(baseUrl, NasHttp.client(baseUrl, trustSelfSigned))

/**
 * Login and logout with [moduleId]'s NAS. When [otpCode] is set, DSM is asked to remember this
 * phone (`enable_device_token=yes`, the module's device name) and the returned `did` is stored
 * encrypted for that account. Later calls omit the code and send `device_id`.
 *
 * A successful sign-in clears the account's one-time-code flag, the last sync error and the
 * connection problem of every module on that account, so they stop showing a failure that is now
 * fixed.
 */
suspend fun signInToNas(context: PlatformContext, moduleId: String, otpCode: String?): NasSignIn =
    signInToNas(
        profile = SettingsRepository(context, moduleId).asProfile(),
        store = LocalHealthStore(context.filesPath),
        otpCode = otpCode,
    ).also { if (it is NasSignIn.Success) context.connectionWorks(moduleId) }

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
