package com.myselfmanager.app.modules

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.Prefs
import com.myselfmanager.app.platform.preferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Which modules are turned off, in the "modules" preferences. A module is on until it is turned
 * off, so one new to the app shows up by itself and a phone from before modules keeps everything.
 * Only the switch is stored here: turning a module off deletes nothing.
 */
class ModuleSwitches(private val prefs: Prefs) {
    private val _off = MutableStateFlow(prefs.getStringSet(KEY_OFF, null).orEmpty().toSet())

    /** Ids of the modules that are off. */
    val off: StateFlow<Set<String>> = _off.asStateFlow()

    fun isOn(id: String): Boolean = id !in _off.value

    fun set(id: String, on: Boolean) {
        val next = if (on) _off.value - id else _off.value + id
        if (next == _off.value) return
        prefs.edit().putStringSet(KEY_OFF, next).apply()
        _off.value = next
    }

    companion object {
        const val FILE = "modules"
        private const val KEY_OFF = "off"
    }
}

fun PlatformContext.moduleSwitches(): ModuleSwitches = ModuleSwitches(preferences(ModuleSwitches.FILE))
