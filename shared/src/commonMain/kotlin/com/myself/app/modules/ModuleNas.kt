package com.myself.app.modules

import com.myself.app.migration.NasFolderMigration
import com.myself.app.migration.NasFolderRename
import com.myself.app.nas.NasHttp
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.SynologyException
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.sync.SyncOutcome
import com.myself.app.sync.asProfile
import com.myself.app.sync.isConnectionProblem
import com.myself.app.sync.recordConnectionFailure
import kotlin.coroutines.cancellation.CancellationException

/**
 * What a module keeps on the NAS. The skeleton holds the connection (address, sign-in, the trusted
 * phone), schedules the syncs and keeps their log and alert; each module owns its folders below the
 * base folder and what it reads and writes there, through [withModuleNas]. A module that is off
 * does not touch the NAS: its sync is skipped and [withModuleNas] does nothing for it.
 */
interface ModuleNas {
    /** Its folders' older names (and its files'), renamed once per phone by [NasFolderMigration]. */
    val renames: List<NasFolderRename> get() = emptyList()

    /** It sends past days: Settings → Sync offers "Send past days" while it is on. */
    val sendsPastDays: Boolean get() = false

    /**
     * Its part of a sync ("Sync now", the scheduled runs, or past days when [backfillDays] is set),
     * run only while the module is on. Null when it had nothing to say.
     */
    suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? = null
}

/**
 * Opens a NAS session for [module] at [folder] (a path below the base folder; the base folder
 * itself when null), runs [block] and closes the session, keeping the phone's device id. Null,
 * without touching the NAS, when the NAS is not set up or the module is off. The folders'
 * one-time renames run first.
 *
 * It keeps each failure where it is shown, then throws it: a failed connection (sign-in, code,
 * out of reach) in the sync status, for the top of Settings and Today; anything else the NAS
 * refused as the module's problem, for its card on Home ([NasProblems]). A [block] that returns
 * clears the module's problem; one that finds a problem without throwing (a file the NAS refused)
 * sets it after.
 */
suspend fun <T> withModuleNas(
    context: PlatformContext,
    module: AppModule,
    folder: String?,
    block: suspend (NasUploadSession) -> T,
): T? {
    if (!context.moduleSwitches().isOn(module.id)) return null
    val repository = SettingsRepository(context)
    val settings = repository.get()
    val problems = context.nasProblems()
    if (!settings.isComplete) {
        problems.set(module.id, null)
        return null
    }
    val status = LocalHealthStore(context.filesPath)
    val profile = repository.asProfile()
    NasFolderMigration.ensure(context, settings)
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val session = try {
        SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned)).openSession(
            username = settings.username,
            password = settings.password,
            destinationFolder = folder?.let(settings::folder) ?: settings.baseFolderPath(),
            deviceId = settings.deviceId,
            deviceName = settings.deviceName,
        )
    } catch (e: SynologyException) {
        if (e.isConnectionProblem()) recordConnectionFailure(profile, status, settings.deviceId, e) else problems.set(module.id, nasProblemLine(e.message))
        throw e
    }
    // Signed in: whatever was wrong with the connection no longer is.
    status.clearError()
    try {
        val result = block(session)
        problems.set(module.id, null)
        return result
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is SynologyException && e.isConnectionProblem()) {
            recordConnectionFailure(profile, status, settings.deviceId, e)
        } else {
            problems.set(module.id, nasProblemLine(e.message))
        }
        throw e
    } finally {
        runCatching { session.close() }
        session.deviceId?.let { repository.updateSession(it, otpNeeded = false) }
    }
}
