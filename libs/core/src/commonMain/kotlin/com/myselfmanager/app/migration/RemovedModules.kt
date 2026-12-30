package com.myselfmanager.app.migration

import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.Prefs
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.platform.securePreferences

/*
 * Modules an older version had and this one doesn't. Nutrition (a meal plan, its recipes and
 * fasting) went in December 2026: Meal Planner took its place. What it left on the phone is
 * cleared once: its files, its preferences, its NAS (password included) and its reminder switches.
 * Its alarms and notification channels go with an older version's, each time the reminders are
 * planned and the channels made. Its folder on the NAS is left as it is.
 *
 * The NAS went in December 2026 too: the Myself Manager Server keeps everything. What the phone kept for
 * it is cleared once: each module's address, account and password, the certificates trusted, what
 * the move to the server noted, and the last sync's error. Its folders on the NAS are left as they are.
 */

/** Nutrition's alarms: action → request code. */
internal val REMOVED_ALARM_ACTIONS = mapOf(
    "com.myself.app.MEAL" to 20,
    "com.myself.app.SUPPER" to 15,
    "com.myself.app.BATCH" to 16,
    "com.myself.app.FAST_OPEN" to 17,
    "com.myself.app.FAST_CLOSE" to 18,
    "com.myself.app.FAST_SUMMARY" to 21,
)

/** Nutrition's notification channels: meals, supper and Sunday prep; fasting. */
internal val REMOVED_CHANNEL_IDS = listOf("myself_nutrition", "myself_fasting")

/** Nutrition's switches in the reminders' preferences. */
private val REMOVED_REMINDER_KEYS = listOf("meal", "mealLead", "supper", "batch", "fastWindow", "fastOpen", "fastClose", "fastSummary")

private const val DONE_FILE = "myself_removed"
private const val NUTRITION = "nutri"
private const val NAS = "nas"

/** The NAS's plain preferences: the move to the server, the switches for a copy there, the files' revisions. */
internal val NAS_FILES = listOf("nas_to_server", "module_nas", "nas_json")

/** The last sync's success and error, which only the NAS wrote. */
private const val NAS_SNAPSHOT = "sync-snapshot.json"

/** Clears what Nutrition and the NAS left on the phone; nothing after the first time. */
fun clearRemovedModules(context: PlatformContext) {
    val done = context.preferences(DONE_FILE)
    if (!done.getBoolean(NUTRITION, false)) clearNutrition(context, done)
    if (!done.getBoolean(NAS, false)) clearNas(context, done)
}

private fun clearNutrition(context: PlatformContext, done: Prefs) {
    (context.filesPath / NUTRITION).deleteRecursively()
    context.preferences("myself_nutri").edit().clear().commit()
    // Its NAS password: the encrypted store can fail to open (a keystore that was reset).
    runCatching { context.securePreferences("nas_settings_$NUTRITION").edit().clear().commit() }
    val reminders = context.preferences("myself_manager_reminders").edit()
    REMOVED_REMINDER_KEYS.forEach(reminders::remove)
    reminders.commit()
    done.edit().putBoolean(NUTRITION, true).commit()
}

private fun clearNas(context: PlatformContext, done: Prefs) {
    // Each module's, the one they all shared before, the certificates: each on its own, as the
    // encrypted store can fail to open (a keystore that was reset).
    (Modules.all.map { "nas_settings_${it.id}" } + "nas_settings" + "nas_trust").forEach { name ->
        runCatching { context.securePreferences(name).edit().clear().commit() }
    }
    NAS_FILES.forEach { context.preferences(it).edit().clear().commit() }
    (context.filesPath / NAS_SNAPSHOT).delete()
    done.edit().putBoolean(NAS, true).commit()
}
