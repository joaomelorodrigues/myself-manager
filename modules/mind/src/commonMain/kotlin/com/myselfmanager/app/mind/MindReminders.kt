package com.myselfmanager.app.mind

import com.myselfmanager.app.notify.ModuleReminder
import com.myselfmanager.app.notify.NoticeChannel
import com.myselfmanager.app.notify.ReminderKind
import com.myselfmanager.app.notify.ReminderPrefs
import com.myselfmanager.app.notify.TimedNote
import com.myselfmanager.app.notify.lisbonNow
import com.myselfmanager.app.notify.nextDailyAlarm
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath

/** Mind's reminders: the session (tomorrow's once today's is done) and the evening wellbeing. */
object MindReminders {
    const val ACTION_MIND = "com.myselfmanager.app.MIND"
    const val ACTION_WELLBEING = "com.myselfmanager.app.WELLBEING"

    private val session = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_MIND, 22, NoticeChannel.MIND, "Mind session", "A few minutes of focus, when you can.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.mindEnabled(context)

        override fun next(context: PlatformContext) = TimedNote(
            nextDailyAlarm(lisbonNow(), ReminderPrefs.mindHour(context), ReminderPrefs.mindMinute(context), doneToday(context)),
            kind.title,
            kind.body,
        )

        override fun stillWanted(context: PlatformContext) = enabled(context) && !doneToday(context)
    }

    private val wellbeing = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_WELLBEING, 23, NoticeChannel.MIND, "Wellbeing", "Three good things, if you fancy it. Not a workout.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.wellbeingEnabled(context)

        override fun next(context: PlatformContext) = TimedNote(
            nextDailyAlarm(lisbonNow(), ReminderPrefs.wellbeingHour(context), ReminderPrefs.wellbeingMinute(context)),
            kind.title,
            kind.body,
        )
    }

    val all: List<ModuleReminder> = listOf(session, wellbeing)

    private fun doneToday(context: PlatformContext): Boolean {
        val today = lisbonNow().date.toString()
        return MindStore(context.filesPath).read().attempts.any { attemptDay(it.at) == today }
    }
}
