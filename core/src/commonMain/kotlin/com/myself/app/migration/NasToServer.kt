package com.myself.app.migration

import com.myself.app.modules.AppModule
import com.myself.app.modules.NasJsonFile
import com.myself.app.modules.nasCopies
import com.myself.app.modules.openModuleNas
import com.myself.app.nas.NasUploadSession
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.preferences
import com.myself.app.server.RecordQueue
import com.myself.app.server.ServerSettings
import com.myself.app.server.serverSettings
import com.myself.app.settings.nasSettings
import com.myself.app.sharelink.EntryChange
import kotlin.coroutines.cancellation.CancellationException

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
        if (!context.nasCopies().isOn(module.id)) {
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
}
