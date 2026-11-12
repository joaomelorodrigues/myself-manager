package com.myself.app.treino

import com.myself.app.platform.PlatformContext
import com.myself.app.platform.preferences
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber

/** Local choice only. There is no existing NAS file for training preferences. */
object TennisPrefs {
    private const val FILE = "myself_tennis"

    fun days(context: PlatformContext): Set<DayOfWeek> {
        val store = prefs(context)
        if (!store.contains("days")) return emptySet()
        return store.getStringSet("days", emptySet()).orEmpty().mapNotNull { token ->
            token.toIntOrNull()?.let { runCatching { DayOfWeek(it) }.getOrNull() }
        }.toSet()
    }

    fun save(context: PlatformContext, days: Set<DayOfWeek>) {
        prefs(context).edit().putStringSet("days", days.map { it.isoDayNumber.toString() }.toSet()).commit()
    }

    private fun prefs(context: PlatformContext) = context.preferences(FILE)
}
