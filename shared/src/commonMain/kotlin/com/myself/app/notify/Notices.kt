package com.myself.app.notify

import com.myself.app.platform.PlatformContext

enum class NoticeChannel(val id: String, val label: String, val description: String) {
    WORKOUT("myself_workout", "Treino", "Sessão, descanso e envio para o NAS."),
    NUTRI("myself_nutrition", "Nutrição", "Refeições, ceia e preparação de domingo."),
    FASTING("myself_fasting", "Jejum", "Abertura, fecho e resumo da janela."),
    SLEEP("myself_sleep", "Sono", "Hora de deitar."),
    MIND("myself_mind", "Mente", "Lembrete da sessão de foco."),
    NAS("myself_nas", "NAS", "Quando o envio para o NAS precisa de ti."),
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
