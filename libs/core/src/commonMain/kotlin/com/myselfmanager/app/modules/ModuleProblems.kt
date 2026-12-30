package com.myselfmanager.app.modules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.Prefs
import com.myselfmanager.app.platform.preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Each module's state with the Myself Manager Server, which the module shows on its card on Home and in
 * its settings: when it last synced, and its last problem. A problem is either its own (Health
 * Connect, what the server refused) or the connection's when the module tried to send and could
 * not (sign-in, the server out of reach). The module's next sync that works clears both; a
 * sign-in that works clears the connection problem of every module on that account
 * ([connectionWorks]).
 */
class ModuleProblems(private val prefs: Prefs) {
    /** What the module shows: its own problem, else the connection's. Null when there is none. */
    fun of(id: String): String? = own(id) ?: connection(id)

    /** Its own problem (not the connection's). */
    fun own(id: String): String? = read(KEY + id)

    /** The connection's problem, when this module last tried to send. */
    fun connection(id: String): String? = read(LINK + id)

    /** When the module last synced (an ISO time), or null when it never has. */
    fun syncedAt(id: String): String? = read(SYNCED + id)

    /** Its own problem; null clears it. */
    fun set(id: String, problem: String?) = write(KEY + id, problem)

    /** The connection failed when the module tried to send; null clears it. */
    fun setConnection(id: String, problem: String?) = write(LINK + id, problem)

    /** Its sync worked at [at]: no problem of its own or of the connection any more. */
    fun worked(id: String, at: String) {
        write(KEY + id, null)
        write(LINK + id, null)
        write(SYNCED + id, at)
    }

    /** Nothing to show (the module is not on a server). */
    fun clear(id: String) {
        write(KEY + id, null)
        write(LINK + id, null)
    }

    /** The connection works again for these modules (a sign-in on their account did): none shows its failure any more. */
    fun connectionWorks(ids: Collection<String>) {
        ids.forEach { write(LINK + it, null) }
    }

    private fun read(key: String): String? = prefs.getString(key, null)?.takeIf { it.isNotBlank() }

    private fun write(key: String, value: String?) {
        val clean = value?.trim()?.takeIf { it.isNotEmpty() }
        if (read(key) == clean) return
        val editor = prefs.edit()
        if (clean == null) editor.remove(key) else editor.putString(key, clean)
        editor.commit()
        _changes.update { it + 1 }
    }

    companion object {
        /** Its name from the NAS's time. */
        const val FILE = "nas_problems"
        private const val KEY = "problem_"
        private const val LINK = "connection_"
        private const val SYNCED = "synced_"
        private val _changes = MutableStateFlow(0)

        /** Ticks on every change, so a card on Home shows what a sync in the background found. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}

fun PlatformContext.moduleProblems(): ModuleProblems = ModuleProblems(preferences(ModuleProblems.FILE))

/** [module]'s problem (its own, else the connection's), for its card on Home; null when there is none. */
@Composable
fun moduleProblem(module: AppModule): String? {
    val context = LocalPlatformContext.current
    val tick by ModuleProblems.changes.collectAsState()
    return remember(tick, module.id) { context.moduleProblems().of(module.id) }
}
