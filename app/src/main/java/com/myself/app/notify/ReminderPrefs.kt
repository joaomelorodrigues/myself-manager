package com.myself.app.notify

import android.content.Context

object ReminderPrefs {
    private const val FILE = "myself_reminders"

    fun trainingEnabled(context: Context) = prefs(context).getBoolean("training", true)
    fun trainingHour(context: Context) = prefs(context).getInt("hour", 18)
    fun trainingMinute(context: Context) = prefs(context).getInt("minute", 0)
    fun bedtimeEnabled(context: Context) = prefs(context).getBoolean("bed", true)
    fun restEnabled(context: Context) = prefs(context).getBoolean("rest", true)
    fun supperEnabled(context: Context) = prefs(context).getBoolean("supper", false)
    fun batchEnabled(context: Context) = prefs(context).getBoolean("batch", false)
    fun fastWindowEnabled(context: Context) = prefs(context).getBoolean("fastWindow", false)
    fun morningEnabled(context: Context) = prefs(context).getBoolean("morning", true)
    fun morningHour(context: Context) = prefs(context).getInt("morningHour", 8)
    fun morningMinute(context: Context) = prefs(context).getInt("morningMinute", 0)
    fun mealEnabled(context: Context) = prefs(context).getBoolean("meal", true)
    fun mealLead(context: Context) = prefs(context).getInt("mealLead", 15).takeIf { it in listOf(5, 10, 15, 30) } ?: 15
    fun fastOpenEnabled(context: Context) = flag(context, "fastOpen", "fastWindow")
    fun fastCloseEnabled(context: Context) = flag(context, "fastClose", "fastWindow")
    fun fastSummaryEnabled(context: Context) = prefs(context).getBoolean("fastSummary", false)
    fun nasEnabled(context: Context) = prefs(context).getBoolean("nas", true)
    fun menteEnabled(context: Context) = prefs(context).getBoolean("mente", false)
    fun menteHour(context: Context) = prefs(context).getInt("menteHour", 8)
    fun menteMinute(context: Context) = prefs(context).getInt("menteMinute", 0)
    fun bemEstarEnabled(context: Context) = prefs(context).getBoolean("bemestar", false)
    fun bemEstarHour(context: Context) = prefs(context).getInt("bemestarHour", 21)
    fun bemEstarMinute(context: Context) = prefs(context).getInt("bemestarMinute", 30)

    fun setTraining(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("training", enabled).apply()
    fun setTrainingTime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit().putInt("hour", hour).putInt("minute", minute).apply()
    }
    fun setBedtime(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("bed", enabled).apply()
    fun setRest(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("rest", enabled).apply()
    fun setSupper(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("supper", enabled).apply()
    fun setBatch(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("batch", enabled).apply()
    fun setFastWindow(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("fastWindow", enabled).apply()
    fun setMorning(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("morning", enabled).apply()
    fun setMorningTime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit().putInt("morningHour", hour).putInt("morningMinute", minute).apply()
    }
    fun setMeal(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("meal", enabled).apply()
    fun setMealLead(context: Context, minutes: Int) = prefs(context).edit().putInt("mealLead", minutes).apply()
    fun setFastOpen(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("fastOpen", enabled).apply()
    fun setFastClose(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("fastClose", enabled).apply()
    fun setFastSummary(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("fastSummary", enabled).apply()
    fun setNas(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("nas", enabled).apply()
    fun setMente(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("mente", enabled).apply()
    fun setMenteTime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit().putInt("menteHour", hour).putInt("menteMinute", minute).apply()
    }
    fun setBemEstar(context: Context, enabled: Boolean) = prefs(context).edit().putBoolean("bemestar", enabled).apply()
    fun setBemEstarTime(context: Context, hour: Int, minute: Int) {
        prefs(context).edit().putInt("bemestarHour", hour).putInt("bemestarMinute", minute).apply()
    }

    private fun flag(context: Context, key: String, legacy: String): Boolean {
        val store = prefs(context)
        return if (store.contains(key)) store.getBoolean(key, false) else store.getBoolean(legacy, false)
    }

    private fun prefs(context: Context) = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
