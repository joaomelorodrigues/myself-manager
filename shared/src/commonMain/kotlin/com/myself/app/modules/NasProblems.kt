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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Each module's last problem with the NAS, which the module shows on its card on Home: what failed
 * for the module's own reasons (Health Connect, its folder, its files). The module's next NAS
 * action that works clears it. A problem with the connection itself (sign-in, one-time code,
 * address, out of reach) is not kept here: it is the skeleton's, at the top of Settings and on
 * Today ([com.myself.app.sync.nasAlert]).
 */
class NasProblems(private val prefs: Prefs) {
    fun of(id: String): String? = prefs.getString(KEY + id, null)?.takeIf { it.isNotBlank() }

    fun set(id: String, problem: String?) {
        val clean = problem?.trim()?.takeIf { it.isNotEmpty() }
        if (of(id) == clean) return
        val editor = prefs.edit()
        if (clean == null) editor.remove(KEY + id) else editor.putString(KEY + id, clean)
        editor.commit()
        _changes.update { it + 1 }
    }

    companion object {
        const val FILE = "nas_problems"
        private const val KEY = "problem_"
        private val _changes = MutableStateFlow(0)

        /** Ticks on every change, so a card on Home shows what a sync in the background found. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}

fun PlatformContext.nasProblems(): NasProblems = NasProblems(preferences(NasProblems.FILE))

/** [module]'s problem with the NAS, as the module wrote it, for its card on Home; null when there is none. */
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
            "Its folder on the NAS isn't valid. Check the base folder in Settings."
        else -> head.substringBefore(". ").trimEnd('.').take(120).ifBlank { "The NAS refused it" } + "."
    }
}
