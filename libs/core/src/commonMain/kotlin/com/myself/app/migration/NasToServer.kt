package com.myself.app.migration

import com.myself.app.export.LisbonTime
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleSwitches
import com.myself.app.modules.NasJsonFile
import com.myself.app.modules.connectionProblemLine
import com.myself.app.modules.connectionWorks
import com.myself.app.modules.nasProblemLine
import com.myself.app.modules.nasProblems
import com.myself.app.nas.NasHttp
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.SynologyAuthFailed
import com.myself.app.nas.SynologyDeviceTokenRevoked
import com.myself.app.nas.SynologyException
import com.myself.app.nas.SynologyOtpRejected
import com.myself.app.nas.SynologyTwoFactorRequired
import com.myself.app.nas.SynologyUnreachable
import com.myself.app.nas.sanitizeNasMessage
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.preferences
import com.myself.app.server.RecordQueue
import com.myself.app.server.ServerSettings
import com.myself.app.server.serverSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.settings.nasSettings
import com.myself.app.sharelink.EntryChange
import com.myself.app.store.LocalHealthStore
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock

/**
 * A module that kept its data on the NAS moving to the Myself Server, once per phone, before its
 * first sync there:
 *
 * - With no server yet, it takes the NAS's own host at the server's port ([SERVER_PORT]), so
 *   signing in is all that is left to do.
 * - A module that kept one file there (Lists, Tasks, Meal Planner, [move]): its file on the NAS and
 *   the phone's are brought up to date one last time. What was changed there (by hand, or by an
 *   assistant) since the phone last looked comes down, and goes to the server with the rest.
 * - A module that kept records there, a file each (Workout, Mind, Health, [moveRecords]): every
 *   file is read and queued for the person's own space, with those the phone never had.
 *
 * The NAS copy stays where it is, as an archive. Out of reach (no VPN), it tries again at the next
 * sync, [TRIES] times at most.
 */
object NasToServer {
    /** The Myself Server's port on the NAS (`API_PORT` in its compose file). */
    const val SERVER_PORT = 4010

    private const val FILE = "nas_to_server"
    private const val NAS_COPIES = "module_nas"
    private const val TRIES = 5
    private const val DONE = -1

    suspend fun <T> move(context: PlatformContext, module: AppModule, file: NasJsonFile<T>) = once(context, module) {
        file.syncWith(context) { block -> openModuleNas(context, module, file.folder, block) }?.success != false
    }

    /**
     * Every file in [folders] on the NAS, below the module's base folder, queued for the person's
     * own space: [read] says which records a file is (none for one that isn't: a summary, a
     * conflict copy). The server keeps one of each, so a second phone doing the same changes
     * nothing.
     */
    suspend fun moveRecords(
        context: PlatformContext,
        module: AppModule,
        folders: List<String>,
        queue: RecordQueue,
        read: (folder: String, name: String, text: String) -> List<EntryChange>,
    ) = once(context, module) {
        folders.all { folder ->
            openModuleNas(context, module, folder) { session -> queueRecords(session, folder, queue, read) } != null
        }
    }

    /**
     * Each JSON file in [session]'s folder, read as records and queued; the number queued. Out of
     * reach halfway, it throws: it all goes again next time. A file it can't read is left out.
     */
    internal suspend fun queueRecords(
        session: NasUploadSession,
        folder: String,
        queue: RecordQueue,
        read: (folder: String, name: String, text: String) -> List<EntryChange>,
    ): Int {
        var count = 0
        for (name in session.listNames().filter { it.endsWith(".json") }.sorted()) {
            val text = session.download(name)
            val records = runCatching { read(folder, name, text) }.getOrDefault(emptyList())
            queue.add(records)
            count += records.size
        }
        return count
    }

    /** [work] once per phone for [module], with the server taken from the NAS first; it tries again while [work] says it didn't. */
    private suspend fun once(context: PlatformContext, module: AppModule, work: suspend () -> Boolean) {
        val prefs = context.preferences(FILE)
        val tries = prefs.getInt(module.id, 0)
        if (tries == DONE) return
        val nas = context.nasSettings(module.id).get()
        if (!nas.isComplete) {
            prefs.edit().putInt(module.id, DONE).apply()
            return
        }
        val servers = context.serverSettings()
        if (!servers.get(module.id).isSet) {
            serverOnNas(nas.baseUrl)?.let { servers.save(module.id, ServerSettings(it, nas.trustSelfSigned)) }
        }
        // The switch an older version had for a module's copy on the NAS: one turned off has none to take.
        if (!ModuleSwitches(context.preferences(NAS_COPIES)).isOn(module.id)) {
            prefs.edit().putInt(module.id, DONE).apply()
            return
        }
        val worked = try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        prefs.edit().putInt(module.id, if (worked || tries + 1 >= TRIES) DONE else tries + 1).apply()
    }

    /** [moduleId] has nothing to take from the NAS (a phone set up on the server from the start, a test). */
    fun skip(context: PlatformContext, moduleId: String) {
        context.preferences(FILE).edit().putInt(moduleId, DONE).apply()
    }

    /** "https://192.168.1.20:5001" → "http://192.168.1.20:4010"; null when the address has no host. */
    fun serverOnNas(nasUrl: String): String? {
        val host = nasUrl.trim().substringAfter("://").substringBefore('/').substringBefore('?')
            .let { if (it.startsWith("[")) it.substringBefore(']') + "]" else it.substringBefore(':') }
        if (host.isBlank()) return null
        return "http://$host:$SERVER_PORT"
    }

    /**
     * Opens a session on [module]'s NAS at [folder] (below the base folder), runs [block] and closes
     * the session, keeping the phone's device id; null when its NAS is not set up. Each failure is
     * kept where the module shows it ([com.myself.app.modules.NasProblems]), then thrown: a failed
     * connection (sign-in, code, out of reach) as the connection's problem, anything else the NAS
     * refused as the module's own.
     */
    private suspend fun <T> openModuleNas(
        context: PlatformContext,
        module: AppModule,
        folder: String,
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
        fun keep(e: Exception) {
            if (e is SynologyException && e.isConnectionProblem()) {
                // Kept in the sync status; a code DSM wants is asked for, as a sync does.
                when (e) {
                    is SynologyDeviceTokenRevoked, is SynologyOtpRejected -> repository.updateSession(null, otpNeeded = true)
                    is SynologyTwoFactorRequired -> repository.updateSession(settings.deviceId, otpNeeded = true)
                    else -> Unit
                }
                status.recordError(LisbonTime.format(Clock.System.now()), sanitizeNasMessage(e.message))
                problems.setConnection(module.id, connectionProblemLine(e.message))
            } else {
                problems.set(module.id, nasProblemLine(e.message))
            }
        }
        val base = normalizeNasBaseUrl(settings.baseUrl)
        val session = try {
            SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned)).openSession(
                username = settings.username,
                password = settings.password,
                destinationFolder = settings.folder(folder),
                deviceId = settings.deviceId,
                deviceName = settings.deviceName,
            )
        } catch (e: SynologyException) {
            keep(e)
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
            keep(e)
            throw e
        } finally {
            runCatching { session.close() }
            session.deviceId?.let { repository.updateSession(it, otpNeeded = false) }
        }
    }

    /**
     * A failure of the connection itself (sign-in, one-time code, out of reach), the same for every
     * module on that account. Anything else the NAS refuses (a folder, a file) is the module's own.
     */
    private fun SynologyException.isConnectionProblem(): Boolean =
        this is SynologyTwoFactorRequired || this is SynologyOtpRejected || this is SynologyAuthFailed || this is SynologyUnreachable
}
