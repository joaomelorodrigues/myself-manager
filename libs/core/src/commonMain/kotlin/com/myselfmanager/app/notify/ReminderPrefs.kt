package com.myselfmanager.app.notify

import com.myselfmanager.app.migration.migrateReminderPrefs
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.preferences

object ReminderPrefs {
    private const val FILE = "myself_manager_reminders"

    fun trainingEnabled(context: PlatformContext) = prefs(context).getBoolean("training", true)
    fun trainingHour(context: PlatformContext) = prefs(context).getInt("hour", 18)
    fun trainingMinute(context: PlatformContext) = prefs(context).getInt("minute", 0)
    fun bedtimeEnabled(context: PlatformContext) = prefs(context).getBoolean("bed", true)
    fun restEnabled(context: PlatformContext) = prefs(context).getBoolean("rest", true)
    fun morningEnabled(context: PlatformContext) = prefs(context).getBoolean("morning", true)
    fun morningHour(context: PlatformContext) = prefs(context).getInt("morningHour", 8)
    fun morningMinute(context: PlatformContext) = prefs(context).getInt("morningMinute", 0)
    /**
     * [moduleId]'s server alerts; until it is set, the one switch all modules had before (on). The
     * keys keep their names from the NAS's time.
     */
    fun serverAlertsOn(context: PlatformContext, moduleId: String) =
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
    fun setMorning(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("morning", enabled).apply()
    fun setMorningTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("morningHour", hour).putInt("morningMinute", minute).apply()
    }
    fun setServerAlerts(context: PlatformContext, moduleId: String, enabled: Boolean) =
        prefs(context).edit().putBoolean("nas_$moduleId", enabled).apply()
    fun setMind(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("mind", enabled).apply()
    fun setMindTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("mindHour", hour).putInt("mindMinute", minute).apply()
    }
    fun setWellbeing(context: PlatformContext, enabled: Boolean) = prefs(context).edit().putBoolean("wellbeing", enabled).apply()
    fun setWellbeingTime(context: PlatformContext, hour: Int, minute: Int) {
        prefs(context).edit().putInt("wellbeingHour", hour).putInt("wellbeingMinute", minute).apply()
    }

    private fun prefs(context: PlatformContext) = context.preferences(FILE).also(::migrateReminderPrefs)
}
