package com.myselfmanager.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.myselfmanager.app.platform.PlatformContext

/**
 * AlarmManager → [ReminderReceiver]. Exact when "Alarms & reminders" is allowed,
 * otherwise inexact. The broadcast carries the action, the request code and the
 * "title"/"body" extras the receiver shows.
 */
actual object ReminderAlarms {
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    actual fun schedule(context: PlatformContext, alarm: ReminderAlarm) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pending(context, alarm.action, alarm.request, alarm.title, alarm.body)
        val canExact = if (Build.VERSION.SDK_INT >= 31) manager.canScheduleExactAlarms() else true
        if (canExact) {
            manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.atMillis, pending)
        } else {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, alarm.atMillis, pending)
        }
    }

    actual fun cancel(context: PlatformContext, action: String, request: Int) {
        context.getSystemService(AlarmManager::class.java)
            ?.cancel(pending(context, action, request, null, null))
    }

    private fun pending(context: Context, action: String, request: Int, title: String?, body: String?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        if (title != null) intent.putExtra(EXTRA_TITLE, title)
        if (body != null) intent.putExtra(EXTRA_BODY, body)
        return PendingIntent.getBroadcast(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
