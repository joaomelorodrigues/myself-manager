package com.myself.app.modules

import com.myself.app.migration.NasFolderMigration
import com.myself.app.migration.NasFolderRename
import com.myself.app.nas.NasHttp
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.settings.SettingsRepository
import com.myself.app.sync.SyncOutcome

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
 * without touching the NAS, when the NAS is not set up or the module is off. The folders' one-time
 * renames run first. What the NAS refuses is thrown.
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
    if (!settings.isComplete) return null
    NasFolderMigration.ensure(context, settings)
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val session = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned)).openSession(
        username = settings.username,
        password = settings.password,
        destinationFolder = folder?.let(settings::folder) ?: settings.baseFolderPath(),
        deviceId = settings.deviceId,
        deviceName = settings.deviceName,
    )
    try {
        return block(session)
    } finally {
        runCatching { session.close() }
        session.deviceId?.let { repository.updateSession(it, otpNeeded = false) }
    }
}
