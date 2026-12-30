package com.myselfmanager.app.vitals

import com.myselfmanager.app.notify.ModuleReminder
import com.myselfmanager.app.notify.NoticeChannel
import com.myselfmanager.app.notify.ReminderKind
import com.myselfmanager.app.notify.ReminderPrefs
import com.myselfmanager.app.notify.TimedNote
import com.myselfmanager.app.notify.lisbonNow
import com.myselfmanager.app.notify.nextDailyAlarm
import com.myselfmanager.app.platform.PlatformContext

/** Health's reminder: bedtime, at 23:00. */
object VitalsReminders {
    const val ACTION_BED = "com.myselfmanager.app.BED"

    private val bedtime = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_BED, 12, NoticeChannel.SLEEP, "Bedtime", "Aim for 23:30.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.bedtimeEnabled(context)

        override fun next(context: PlatformContext) = TimedNote(nextDailyAlarm(lisbonNow(), 23, 0), kind.title, kind.body)
    }

    val all: List<ModuleReminder> = listOf(bedtime)
}
