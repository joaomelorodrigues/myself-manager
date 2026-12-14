package com.myself.app.migration

import com.myself.app.modules.AppModule
import com.myself.app.modules.NasJsonFile
import com.myself.app.modules.nasCopies
import com.myself.app.modules.openModuleNas
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.preferences
import com.myself.app.server.ServerSettings
import com.myself.app.server.serverSettings
import com.myself.app.settings.nasSettings
import kotlin.coroutines.cancellation.CancellationException

/**
 * A module that kept its file on the NAS (Lists, Tasks, Meal Planner) moving to the Myself Server,
 * once per phone, before its first sync there:
 *
 * - With no server yet, it takes the NAS's own host at the server's port ([SERVER_PORT]), so
 *   signing in is all that is left to do.
 * - Its file on the NAS and the phone's are brought up to date one last time: what was changed
 *   there (by hand, or by an assistant) since the phone last looked comes down, and goes to the
 *   server with the rest.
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

    suspend fun <T> move(context: PlatformContext, module: AppModule, file: NasJsonFile<T>) {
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
            file.syncWith(context) { block -> openModuleNas(context, module, file.folder, block) }?.success != false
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
