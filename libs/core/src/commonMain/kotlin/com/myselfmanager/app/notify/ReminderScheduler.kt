package com.myselfmanager.app.notify

import com.myselfmanager.app.migration.LEGACY_ALARM_ACTIONS
import com.myselfmanager.app.migration.REMOVED_ALARM_ACTIONS
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.modules.remindersOff
import com.myselfmanager.app.platform.PlatformContext

/**
 * What a reminder shows. [title]/[body] are the fallbacks; most reminders compute their own text
 * when they are planned.
 */
data class ReminderKind(
    /** Its stable key: the alarm's action. A new alarm with the same key replaces the old one. */
    val action: String,
    /** Notification id and alarm request code. */
    val request: Int,
    val channel: NoticeChannel,
    val title: String,
    val body: String,
    val openWorkout: Boolean = false,
    /**
     * Planned again with the others ([ReminderScheduler.reschedule]) and after it fires. False for
     * one its module sets itself, at the moment (the end of rest), which a reschedule leaves alone.
     */
    val planned: Boolean = true,
    /** Not shown while the app is on screen, where the module already says it (the rest countdown). */
    val quietWhileOpen: Boolean = false,
)

/**
 * A reminder a module owns ([com.myselfmanager.app.modules.AppModule.reminders]): its switch, when it
 * fires next and whether it is still wanted when it does. [ReminderScheduler] plans them all.
 */
interface ModuleReminder {
    val kind: ReminderKind

    /** Its switch, on its module's settings page. */
    fun enabled(context: PlatformContext): Boolean

    /**
     * When it fires next (a Lisbon wall-clock time) and what it says; null when there is nothing
     * to remind of, and it is cancelled. Only asked of a [ReminderKind.planned] one that is on.
     */
    fun next(context: PlatformContext): TimedNote? = null

    /** Checked when it fires: one switched off, or already done today, stays quiet. */
    fun stillWanted(context: PlatformContext): Boolean = enabled(context)
}

/**
 * Plans the modules' reminders ([ModuleReminder]) and hands each one to [ReminderAlarms]. A module
 * that is off has none: they are cancelled like switched-off ones.
 */
object ReminderScheduler {
    /** Every module's reminders, on or off. */
    private val reminders: List<ModuleReminder> get() = Modules.all.flatMap { it.reminders }

    fun kind(action: String?): ReminderKind? = reminders.firstOrNull { it.kind.action == action }?.kind

    fun reschedule(context: PlatformContext) {
        // Alarms an older version set under the old action names would fire beside the new ones,
        // and a removed module's would still fire.
        (LEGACY_ALARM_ACTIONS + REMOVED_ALARM_ACTIONS).forEach { (action, request) -> ReminderAlarms.cancel(context, action, request) }
        val off = context.remindersOff()
        reminders.filter { it.kind.planned }.forEach { reminder ->
            val note = if (reminder.kind.action !in off && reminder.enabled(context)) reminder.next(context) else null
            if (note == null) cancel(context, reminder.kind) else fire(context, reminder.kind, lisbonMillis(note.at), note.title, note.body)
        }
    }

    /** Checked when an alarm fires: a reminder switched off, or already done today, stays quiet. */
    fun stillWanted(context: PlatformContext, action: String?): Boolean =
        reminders.firstOrNull { it.kind.action == action }?.stillWanted(context) ?: false

    /** Sets [kind] to fire at [atMillis]: for one its module sets itself (the end of rest). */
    fun fire(context: PlatformContext, kind: ReminderKind, atMillis: Long, title: String = kind.title, body: String = kind.body) {
        ReminderAlarms.schedule(
            context,
            ReminderAlarm(
                action = kind.action,
                request = kind.request,
                atMillis = atMillis,
                title = title,
                body = body,
                channel = kind.channel,
                openWorkout = kind.openWorkout,
            ),
        )
    }

    fun cancel(context: PlatformContext, kind: ReminderKind) {
        ReminderAlarms.cancel(context, kind.action, kind.request)
    }
}
