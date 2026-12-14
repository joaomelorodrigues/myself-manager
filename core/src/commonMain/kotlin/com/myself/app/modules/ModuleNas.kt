package com.myself.app.modules

import com.myself.app.export.LisbonTime
import com.myself.app.migration.NasFolderMigration
import com.myself.app.migration.NasFolderRename
import com.myself.app.nas.NasHttp
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.SynologyException
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.preferences
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.sync.HistoryProgress
import com.myself.app.sync.SyncOutcome
import com.myself.app.sync.asProfile
import com.myself.app.sync.isConnectionProblem
import com.myself.app.sync.recordConnectionFailure
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * A module's part in the syncs, wherever it keeps its data: the NAS ([ModuleNas]) or the Myself
 * Server ([com.myself.app.server.ModuleServer]). The skeleton schedules the syncs, runs the parts
 * of the modules that are on ([com.myself.app.sync.SyncRunner]) and keeps their log.
 */
interface ModuleSync {
    /** What its alerts tell, under their switch in its settings. */
    val alerts: String

    /**
     * Its part of a sync (the scheduled runs, or past days when [backfillDays] is set),
     * run only while the module is on. Null when it had nothing to say.
     */
    suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? = null

    /**
     * Its "Send now" (or "Sync now"), from its settings: what it has, now. What a sync does for
     * it, unless what it keeps goes up as it changes (Mind) and has nothing for a sync to do.
     * Null when it had nothing to send.
     */
    suspend fun sendNow(context: PlatformContext): SyncOutcome? = sync(context, "manual", null)

    /**
     * Sends its whole history, a day at a time, telling [onProgress] how far it is: the long job
     * the scheduler runs ([com.myself.app.sync.SyncScheduler.enqueueHistory]). Null for a module
     * with no history to send.
     */
    suspend fun sendHistory(context: PlatformContext, onProgress: suspend (HistoryProgress) -> Unit): SyncOutcome? = null
}

/**
 * What a module keeps on the NAS. Each module has its own NAS (address, sign-in, base folder:
 * [com.myself.app.settings.SettingsRepository]), its folders below its base folder, what it reads
 * and writes there (through [withModuleNas]) and its NAS group on its settings page
 * ([ModuleNasSettings]: the connection, its copy on or off, its state, "Send now", its alerts and
 * its history). A module that is off, or whose copy is off ([nasCopies]), does not touch the NAS:
 * its sync is skipped and [withModuleNas] does nothing for it.
 */
interface ModuleNas : ModuleSync {
    override val alerts: String get() = "When sending to the NAS needs you"

    /** Its folder below the base folder, shown in its settings; null when it keeps none of its own. */
    val folder: String? get() = null

    /** Its folders' older names (and its files'), renamed once per phone by [NasFolderMigration]. */
    val renames: List<NasFolderRename> get() = emptyList()
}

/**
 * Which modules keep no copy on the NAS: the switch in the NAS group of their settings. Each keeps
 * one until it is turned off; turning it off deletes nothing, on the phone or on the NAS.
 */
fun PlatformContext.nasCopies(): ModuleSwitches = ModuleSwitches(preferences(NAS_COPIES_FILE))

private const val NAS_COPIES_FILE = "module_nas"

/** [module] keeps a copy on the NAS now: it has a side there, it is on and its copy is on. */
fun PlatformContext.keepsNasCopy(module: AppModule): Boolean =
    module.nas != null && moduleSwitches().isOn(module.id) && nasCopies().isOn(module.id)

/**
 * Opens a NAS session for [module] at [folder] (a path below the base folder; the base folder
 * itself when null), runs [block] and closes the session, keeping the phone's device id. Null,
 * without touching the NAS, when the NAS is not set up, the module is off or keeps no copy there.
 * The folders' one-time renames run first.
 *
 * It keeps each failure where the module shows it ([NasProblems]), then throws it: a failed
 * connection (sign-in, code, out of reach) as the connection's problem for this module (and in
 * the sync status, which asks for a one-time code); anything else the NAS refused as the module's
 * own. A [block] that returns clears both and marks when the module last synced; one that finds a
 * problem without throwing (a file the NAS refused) sets it after.
 */
suspend fun <T> withModuleNas(
    context: PlatformContext,
    module: AppModule,
    folder: String?,
    block: suspend (NasUploadSession) -> T,
): T? {
    if (!context.keepsNasCopy(module)) return null
    return openModuleNas(context, module, folder, block)
}

/**
 * [withModuleNas] for a module that may have left the NAS (its last copy there taken once,
 * [com.myself.app.migration.NasToServer]): null only when its NAS is not set up.
 */
internal suspend fun <T> openModuleNas(
    context: PlatformContext,
    module: AppModule,
    folder: String?,
    block: suspend (NasUploadSession) -> T,
): T? {
    val repository = SettingsRepository(context, module.id)
    val settings = repository.get()
    val problems = context.nasProblems()
    if (!settings.isComplete) {
        problems.clear(module.id)
        return null
    }
    val status = LocalHealthStore(context.filesPath)
    val profile = repository.asProfile()
    NasFolderMigration.ensure(context, module.id, settings)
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
        if (e.isConnectionProblem()) {
            recordConnectionFailure(profile, status, settings.deviceId, e)
            problems.setConnection(module.id, connectionProblemLine(e.message))
        } else {
            problems.set(module.id, nasProblemLine(e.message))
        }
        throw e
    }
    // Signed in: whatever was wrong with the connection no longer is, for every module on this account.
    status.clearError()
    context.connectionWorks(module.id)
    try {
        val result = block(session)
        problems.worked(module.id, LisbonTime.format(Clock.System.now()))
        return result
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        if (e is SynologyException && e.isConnectionProblem()) {
            recordConnectionFailure(profile, status, settings.deviceId, e)
            problems.setConnection(module.id, connectionProblemLine(e.message))
        } else {
            problems.set(module.id, nasProblemLine(e.message))
        }
        throw e
    } finally {
        runCatching { session.close() }
        session.deviceId?.let { repository.updateSession(it, otpNeeded = false) }
    }
}
