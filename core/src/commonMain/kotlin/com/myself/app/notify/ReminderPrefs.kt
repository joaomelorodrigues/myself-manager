package com.myself.app.notify

import com.myself.app.migration.migrateReminderPrefs
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.preferences

object ReminderPrefs {
    private const val FILE = "myself_reminders"

    fun trainingEnabled(context: PlatformContext) = prefs(context).getBoolean("training", true)
    fun trainingHour(context: PlatformContext) = prefs(context).getInt("hour", 18)
    fun trainingMinute(context: PlatformContext) = prefs(context).getInt("minute", 0)
    fun bedtimeEnabled(context: PlatformContext) = prefs(context).getBoolean("bed", true)
    fun restEnabled(context: PlatformContext) = prefs(context).getBoolean("rest", true)
    fun supperEnabled(context: PlatformContext) = prefs(context).getBoolean("supper", false)
    fun batchEnabled(context: PlatformContext) = prefs(context).getBoolean("batch", false)
    fun fastWindowEnabled(context: PlatformContext) = prefs(context).getBoolean("fastWindow", false)
    fun morningEnabled(context: PlatformContext) = prefs(context).getBoolean("morning", true)
    fun morningHour(context: PlatformContext) = prefs(context).getInt("morningHour", 8)
    fun morningMinute(context: PlatformContext) = prefs(context).getInt("morningMinute", 0)
    fun mealEnabled(context: PlatformContext) = prefs(context).getBoolean("meal", true)
    fun mealLead(context: PlatformContext) = prefs(context).getInt("mealLead", 15).takeIf { it in listOf(5, 10, 15, 30) } ?: 15
    fun fastOpenEnabled(context: PlatformContext) = flag(context, "fastOpen", "fastWindow")
    fun fastCloseEnabled(context: PlatformContext) = flag(context, "fastClose", "fastWindow")
    fun fastSummaryEnabled(context: PlatformContext) = prefs(context).getBoolean("fastSummary", false)
    /** [moduleId]'s NAS alerts; until it is set, the one switch all modules had before (on). */
    fun nasEnabled(context: PlatformContext, moduleId: String) =
        prefs(context).getBoolean("nas_$moduleId", prefs(context).getBoolean("nas", true))
    fun mindEnabled(context: PlatformContext) = prefs(context).getBoolean("mind", false)
    fun mindHour(context: PlatformContext) = prefs(context).getInt("mindHour", 8)
    fun mindMinute(context: PlatformContext) = prefs(context).getInt("mindMinute", 0)
    fun wellbeingEnabled(context: PlatformContext) = prefs(context).getBoolean("wellbeing", false)
    fun wellbeingHour(context: PlatformContext) = prefs(context).getInt("wellbeingHour", 21)
    fun wellbeingMinute(context: PlatformContext) = prefs(context).getInt("wellbeingMinute", 30)

    fun setTraining(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("training", enabled).apply()
    fun setTrainingTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("hour", hour).putInt("minute", minute).apply()
    }
    fun setBedtime(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("bed", enabled).apply()
    fun setRest(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("rest", enabled).apply()
    fun setSupper(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("supper", enabled).apply()
    fun setBatch(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("batch", enabled).apply()
    fun setFastWindow(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("fastWindow", enabled).apply()
    fun setMorning(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("morning", enabled).apply()
    fun setMorningTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("morningHour", hour).putInt("morningMinute", minute).apply()
    }
    fun setMeal(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("meal", enabled).apply()
    fun setMealLead(context: PlatformContext, minutes: Int) = prefs(context).edit().putInt("mealLead", minutes).apply()
    fun setFastOpen(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("fastOpen", enabled).apply()
    fun setFastClose(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("fastClose", enabled).apply()
    fun setFastSummary(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("fastSummary", enabled).apply()
    fun setNas(context: PlatformContext, moduleId: String, enabled: Boolean) =
        prefs(context).edit().putBoolean("nas_$moduleId", enabled).apply()
    fun setMind(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("mind", enabled).apply()
    fun setMindTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("mindHour", hour).putInt("mindMinute", minute).apply()
    }
    fun setWellbeing(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("wellbeing", enabled).apply()
    fun setWellbeingTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("wellbeingHour", hour).putInt("wellbeingMinute", minute).apply()
    }

    private fun flag(context: PlatformContext, key: String, legacy: String): Boolean {
        val store = prefs(context)
        return if (store.contains(key)) store.getBoolean(key, false) else store.getBoolean(legacy, false)
    }

    private fun prefs(context: PlatformContext) = context.preferences(FILE).also(::migrateReminderPrefs)
}
