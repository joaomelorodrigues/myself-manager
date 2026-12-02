package com.myself.app.notify

import com.myself.app.platform.PlatformContext

enum class NoticeChannel(val id: String, val label: String, val description: String) {
    WORKOUT("myself_workout", "Workout", "Session, rest and sending to the NAS."),
    NUTRI("myself_nutrition", "Nutrition", "Meals, supper and Sunday prep."),
    FASTING("myself_fasting", "Fasting", "Window opening, closing and summary."),
    SLEEP("myself_sleep", "Sleep", "Bedtime."),
    MIND("myself_mind", "Mind", "Focus session reminder."),
    NAS("myself_nas", "NAS", "When sending to the NAS needs you."),
}

/** Shows a notification now. Tapping it opens the app (and the workout when [openWorkout]). */
expect object Notifier {
    fun show(
        context: PlatformContext,
        id: Int,
        title: String,
        text: String,
        openWorkout: Boolean,
        channel: NoticeChannel,
    )
}

/**
 * One reminder at a wall-clock time.
 *
 * Android delivers it through AlarmManager → `ReminderReceiver`, which checks
 * `ReminderScheduler.stillWanted` before showing [title]/[body] and then schedules the
 * next one. iOS hands it to `UNUserNotificationCenter`, which shows it without running
 * app code, so the app reschedules whenever it comes to the foreground or gets a
 * background refresh.
 */
data class ReminderAlarm(
    /** Stable key (`ReminderScheduler.ACTION_*`). A new alarm with the same key replaces the old one. */
    val action: String,
    /** Notification id / PendingIntent request code. */
    val request: Int,
    val atMillis: Long,
    val title: String,
    val body: String,
    val channel: NoticeChannel,
    val openWorkout: Boolean = false,
)

expect object ReminderAlarms {
    fun schedule(context: PlatformContext, alarm: ReminderAlarm)

    fun cancel(context: PlatformContext, action: String, request: Int)
}
