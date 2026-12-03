package com.myself.app.modules

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.Prefs
import com.myself.app.platform.preferences
import com.myself.app.nas.sanitizeNasMessage
import com.myself.app.nas.simpleMessage
import com.myself.app.settings.modulesOnAccount
import com.myself.app.settings.nasSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Each module's state with the NAS, which the module shows on its card on Home and in its
 * settings: when it last synced with the NAS, and its last problem. A problem is either its own (Health
 * Connect, its folder, its files) or the connection's when the module tried to send and could not
 * (sign-in, one-time code, the NAS out of reach). Each module has its own NAS; modules on the
 * same account share its sign-in. The module's next NAS action that works clears both; a sign-in
 * that works clears the connection problem of every module on that account
 * ([PlatformContext.connectionWorks]).
 */
class NasProblems(private val prefs: Prefs) {
    /** What the module shows: its own problem, else the connection's. Null when there is none. */
    fun of(id: String): String? = own(id) ?: connection(id)

    /** Its own problem (not the connection's). */
    fun own(id: String): String? = read(KEY + id)

    /** The connection's problem, when this module last tried to send. */
    fun connection(id: String): String? = read(LINK + id)

    /** When the module last sent to or read from the NAS (an ISO time), or null when it never has. */
    fun syncedAt(id: String): String? = read(SYNCED + id)

    /** Its own problem; null clears it. */
    fun set(id: String, problem: String?) = write(KEY + id, problem)

    /** The connection failed when the module tried to send; null clears it. */
    fun setConnection(id: String, problem: String?) = write(LINK + id, problem)

    /** Its NAS action worked at [at]: no problem of its own or of the connection any more. */
    fun worked(id: String, at: String) {
        write(KEY + id, null)
        write(LINK + id, null)
        write(SYNCED + id, at)
    }

    /** Nothing to show (the NAS is not set up, or it keeps no copy there). */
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
        const val FILE = "nas_problems"
        private const val KEY = "problem_"
        private const val LINK = "connection_"
        private const val SYNCED = "synced_"
        private val _changes = MutableStateFlow(0)

        /** Ticks on every change, so a card on Home shows what a sync in the background found. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}

fun PlatformContext.nasProblems(): NasProblems = NasProblems(preferences(NasProblems.FILE))

/** A sign-in with [moduleId]'s NAS worked: no module on that account shows a connection problem any more. */
fun PlatformContext.connectionWorks(moduleId: String) {
    val ids = modulesOnAccount(nasSettings(moduleId).get()).ifEmpty { listOf(moduleId) }
    nasProblems().connectionWorks(ids)
}

/** [module]'s problem with the NAS (its own, else the connection's), for its card on Home; null when there is none. */
@Composable
fun nasProblem(module: AppModule): String? {
    val context = LocalPlatformContext.current
    val tick by NasProblems.changes.collectAsState()
    return remember(tick, module.id) { context.nasProblems().of(module.id) }
}

/**
 * What the NAS refused, in one plain sentence for a module's card: its folder, its space or its
 * rights; otherwise the first sentence of what DSM said, without codes or its raw answer.
 */
fun nasProblemLine(raw: String?): String {
    val head = sanitizeNasMessage(raw)
        .substringBefore(" DSM response:")
        .replace(Regex("\\s*\\(error -?\\d+\\)"), "")
        .trim()
    return when {
        head.contains("disk space", true) || head.contains("quota", true) -> "The NAS is out of space."
        head.contains("permission", true) || head.contains("refused this file operation", true) ->
            "The NAS account can't write to this folder."
        head.contains("folder", true) || head.contains("destination path", true) ->
            "Its folder on the NAS isn't valid. Check the base folder in its settings, under NAS."
        else -> head.substringBefore(". ").trimEnd('.').take(120).ifBlank { "The NAS refused it" } + "."
    }
}

/**
 * A failed connection, in plain words for a module that tried to send: out of reach says its data
 * waits on the phone; anything the person fixes (password, one-time code, address) says where.
 */
fun connectionProblemLine(raw: String?): String {
    val plain = simpleMessage(raw)
    return if (plain.contains("can't be reached")) plain else "$plain Fix it in its settings, under NAS."
}
