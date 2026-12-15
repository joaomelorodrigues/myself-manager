package com.myself.app.migration

import com.myself.app.modules.Modules
import com.myself.app.nas.NasHttp
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.SynologyUploadFailed
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.preferences
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Renames the modules' folders on the NAS ([Modules.nasRenames], each module naming its own) and the
 * files in them, once per phone. Every call that reads or writes those folders runs [ensure] first
 * (see [com.myself.app.modules.withModuleNas]), so the new folder is never made beside the old one
 * by this phone.
 */
object NasFolderMigration {
    private const val PREFS = "nas_migration"
    private const val DONE = "englishFolders"
    private val lock = Mutex()

    /**
     * Does the renames unless this phone already did. It never throws: with the NAS out of reach
     * the next call tries again, and what the NAS refuses is left as it is (the old folder and
     * names are then still read).
     */
    suspend fun ensure(context: PlatformContext, moduleId: String, settings: NasSettings) {
        if (!settings.isComplete) return
        val prefs = context.preferences(PREFS)
        if (prefs.getBoolean(DONE, false)) return
        lock.withLock {
            if (prefs.getBoolean(DONE, false)) return
            try {
                val base = normalizeNasBaseUrl(settings.baseUrl)
                val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
                val session = client.openSession(
                    username = settings.username,
                    password = settings.password,
                    destinationFolder = settings.baseFolderPath(),
                    deviceId = settings.deviceId,
                    deviceName = settings.deviceName,
                )
                try {
                    try {
                        renameNasFolders(session)
                    } catch (_: SynologyUploadFailed) {
                        // The NAS refused to list or rename: leave it, the old names are still read.
                    }
                    prefs.edit().putBoolean(DONE, true).commit()
                } finally {
                    runCatching { session.close() }
                    session.deviceId?.let { SettingsRepository(context, moduleId).updateSession(it, otpNeeded = false) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Not reachable, or the login failed: the next NAS call tries again.
            }
        }
    }
}

/**
 * On a session opened at the base folder: each old folder takes its new name, unless the new one
 * is already there (then the old one stays, and [legacyNasFiles] still reads it). Then the files
 * in the new folder take their new names, unless a file already has that name.
 */
suspend fun renameNasFolders(session: NasUploadSession, renames: List<NasFolderRename> = Modules.nasRenames) {
    val folders = session.listFolders().toSet()
    for (rename in renames) {
        var hasNew = rename.new in folders
        if (rename.old in folders && !hasNew) hasNew = refusedIsFalse { session.rename(rename.old, rename.new) }
        if (!hasNew) continue
        val names = session.listNames(rename.new)
        val taken = names.toMutableSet()
        for (name in names) {
            val target = rename.newFileName(name)?.takeIf { it !in taken } ?: continue
            if (refusedIsFalse { session.rename("${rename.new}/$name", target) }) taken += target
        }
    }
}

/**
 * Files of a module's folder ([rename] gives its new and old names) that still have an old name or
 * sit in the old folder, as paths below the base folder. Read them before the ones with new names,
 * so a newer copy under the new name wins.
 */
suspend fun legacyNasFiles(session: NasUploadSession, rename: NasFolderRename): List<String> {
    val inOld = session.listNames(rename.old).filter { rename.newFileName(it) != null }.map { "${rename.old}/$it" }
    val inNew = session.listNames(rename.new).filter { rename.newFileName(it) != null }.map { "${rename.new}/$it" }
    return inOld + inNew
}

/** True when [block] ran; false when the NAS refused it. Anything else (no network) is thrown. */
private suspend fun refusedIsFalse(block: suspend () -> Unit): Boolean = try {
    block()
    true
} catch (_: SynologyUploadFailed) {
    false
}
