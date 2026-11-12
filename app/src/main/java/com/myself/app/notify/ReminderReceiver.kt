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
        when (intent.action) {
            ReminderScheduler.ACTION_TRAIN -> show(context, 11, intent, NoticeChannel.TREINO, "Treino daqui a pouco", "Hoje há treino.", openWorkout = true)
            ReminderScheduler.ACTION_MORNING -> show(context, 19, intent, NoticeChannel.TREINO, "Treino de hoje", "Hoje há treino.", openWorkout = true)
            ReminderScheduler.ACTION_BED -> show(context, 12, intent, NoticeChannel.SONO, "Hora de deitar", "Alvo 23:30.")
            ReminderScheduler.ACTION_REST -> {
                // On screen, the countdown and a short vibration already say it.
                if (!AppVisibility.visible) {
                    Notifier.show(context, 13, "Descanso acabou", "Podes continuar a série.", openWorkout = true, channel = NoticeChannel.TREINO)
                }
            }
            ReminderScheduler.ACTION_SUPPER -> show(context, 15, intent, NoticeChannel.NUTRI, "Ceia às 22:30", "Quark, se ainda estiveres na janela.")
            ReminderScheduler.ACTION_BATCH -> show(context, 16, intent, NoticeChannel.NUTRI, "Preparação de domingo", "Refeições da semana, às 10:00.")
            ReminderScheduler.ACTION_FAST_OPEN -> show(context, 17, intent, NoticeChannel.JEJUM, "Janela a abrir", "Faltam 5 minutos.")
            ReminderScheduler.ACTION_FAST_CLOSE -> show(context, 18, intent, NoticeChannel.JEJUM, "Janela a fechar", "Faltam 30 minutos.")
            ReminderScheduler.ACTION_FAST_SUMMARY -> show(context, 21, intent, NoticeChannel.JEJUM, "Jejum de amanhã", "A janela de amanhã já está escolhida.")
            ReminderScheduler.ACTION_MEAL -> show(context, 20, intent, NoticeChannel.NUTRI, "Próxima refeição", "Está quase na hora.")
            ReminderScheduler.ACTION_MENTE -> show(context, 22, intent, NoticeChannel.MENTE, "Sessão Mente", "Uns minutos de foco, quando puderes.")
            ReminderScheduler.ACTION_BEMESTAR -> show(context, 23, intent, NoticeChannel.MENTE, "Bem-estar", "Três coisas boas, se te apetecer. Não é treino.")
        }
        if (intent.action != ReminderScheduler.ACTION_REST) ReminderScheduler.reschedule(context)
    }

    private fun show(
        context: Context,
        id: Int,
        intent: Intent,
        channel: NoticeChannel,
        fallbackTitle: String,
        fallbackBody: String,
        openWorkout: Boolean = false,
    ) {
        Notifier.show(
            context,
            id,
            intent.getStringExtra("title") ?: fallbackTitle,
            intent.getStringExtra("body") ?: fallbackBody,
            openWorkout,
            channel,
        )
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
