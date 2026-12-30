package com.myselfmanager.app.modules

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.Prefs
import com.myselfmanager.app.platform.preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The order Home and Settings → Modules show the modules in, chosen in Settings → Modules and
 * kept in the "modules" preferences beside the switches. Until it is changed it is
 * [Modules.all]'s; a module new to the app goes after the ones already placed.
 */
class ModuleOrder(private val prefs: Prefs) {
    private val _ids = MutableStateFlow(read())

    /** Module ids as placed, first first; empty until the order is changed. */
    val ids: StateFlow<List<String>> = _ids.asStateFlow()

    /**
     * Moves the module [id] [by] places (−1 up, 1 down) among [modules], as they are now shown.
     * Past either end it stays where it is.
     */
    fun move(id: String, by: Int, modules: List<AppModule> = Modules.all) {
        val now = inOrder(modules, _ids.value).map { it.id }.toMutableList()
        val from = now.indexOf(id)
        val to = from + by
        if (from < 0 || to !in now.indices) return
        now.add(to, now.removeAt(from))
        prefs.edit().putString(KEY_ORDER, now.joinToString(SEPARATOR)).apply()
        _ids.value = now
    }

    private fun read(): List<String> =
        prefs.getString(KEY_ORDER, null).orEmpty().split(SEPARATOR).filter { it.isNotBlank() }

    companion object {
        private const val KEY_ORDER = "order"
        private const val SEPARATOR = ","
    }
}

/**
 * [modules] in the order [ids] gives them; those it does not name (new to the app) after them,
 * in the order they came in.
 */
fun inOrder(modules: List<AppModule>, ids: List<String>): List<AppModule> {
    val place = ids.withIndex().associate { it.value to it.index }
    return modules.withIndex()
        .sortedBy { (index, module) -> place[module.id] ?: (ids.size + index) }
        .map { it.value }
}

fun PlatformContext.moduleOrder(): ModuleOrder = ModuleOrder(preferences(ModuleSwitches.FILE))
