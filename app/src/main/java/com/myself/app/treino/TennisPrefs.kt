package com.myself.app.treino

import android.content.Context
import java.time.DayOfWeek

/** Local choice only. There is no existing NAS file for training preferences. */
object TennisPrefs {
    private const val FILE = "myself_tennis"

    fun days(context: Context): Set<DayOfWeek> {
        val store = prefs(context)
        if (!store.contains("days")) return emptySet()
        return store.getStringSet("days", emptySet()).orEmpty().mapNotNull { token ->
            token.toIntOrNull()?.let { runCatching { DayOfWeek.of(it) }.getOrNull() }
        }.toSet()
    }

    fun save(context: Context, days: Set<DayOfWeek>) {
        prefs(context).edit().putStringSet("days", days.map { it.value.toString() }.toSet()).commit()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
