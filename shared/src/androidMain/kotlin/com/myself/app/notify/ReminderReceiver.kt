package com.myself.app.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!ReminderScheduler.stillWanted(context, intent.action)) {
            if (intent.action != ReminderScheduler.ACTION_REST) ReminderScheduler.reschedule(context)
            return
        }
        val kind = ReminderScheduler.kind(intent.action)
        if (kind != null) {
            // Rest: on screen, the countdown and a short vibration already say it.
            if (kind.action != ReminderScheduler.ACTION_REST || !AppVisibility.visible) {
                Notifier.show(
                    context,
                    kind.request,
                    intent.getStringExtra(ReminderAlarms.EXTRA_TITLE) ?: kind.title,
                    intent.getStringExtra(ReminderAlarms.EXTRA_BODY) ?: kind.body,
                    kind.openWorkout,
                    kind.channel,
                )
            }
        }
        if (intent.action != ReminderScheduler.ACTION_REST) ReminderScheduler.reschedule(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in RESCHEDULE_ACTIONS) ReminderScheduler.reschedule(context)
    }

    companion object {
        val RESCHEDULE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            // Granting "Alarms & reminders" later moves every reminder onto the exact clock.
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
