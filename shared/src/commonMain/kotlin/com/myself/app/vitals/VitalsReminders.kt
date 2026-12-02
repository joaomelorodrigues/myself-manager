package com.myself.app.vitals

import com.myself.app.notify.ModuleReminder
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.ReminderKind
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.TimedNote
import com.myself.app.notify.lisbonNow
import com.myself.app.notify.nextDailyAlarm
import com.myself.app.platform.PlatformContext

/** Health's reminder: bedtime, at 23:00. */
object VitalsReminders {
    const val ACTION_BED = "com.myself.app.BED"

    private val bedtime = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_BED, 12, NoticeChannel.SLEEP, "Bedtime", "Aim for 23:30.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.bedtimeEnabled(context)

        override fun next(context: PlatformContext) = TimedNote(nextDailyAlarm(lisbonNow(), 23, 0), kind.title, kind.body)
    }

    val all: List<ModuleReminder> = listOf(bedtime)
}
