package com.myself.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.myself.app.MainActivity
import com.myself.app.R

enum class NoticeChannel(val id: String, val label: String, val description: String) {
    TREINO("myself_treino", "Treino", "Sessão, descanso e envio para o NAS."),
    NUTRI("myself_nutricao", "Nutrição", "Refeições, ceia e preparação de domingo."),
    JEJUM("myself_jejum", "Jejum", "Abertura, fecho e resumo da janela."),
    SONO("myself_sono", "Sono", "Hora de deitar."),
    MENTE("myself_mente", "Mente", "Lembrete da sessão de foco."),
    NAS("myself_nas", "NAS", "Quando o envio para o NAS precisa de ti."),
}

object Notifier {
    const val EXTRA_OPEN_WORKOUT = "open_workout"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java)
        NoticeChannel.entries.forEach { channel ->
            val created = NotificationChannel(channel.id, channel.label, NotificationManager.IMPORTANCE_DEFAULT)
            created.description = channel.description
            manager.createNotificationChannel(created)
        }
    }

    fun show(context: Context, id: Int, title: String, text: String, openWorkout: Boolean, channel: NoticeChannel) {
        ensure(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openWorkout) putExtra(EXTRA_OPEN_WORKOUT, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channel.id)
            .setSmallIcon(R.drawable.ic_stat_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setColor(0xFFD7F25A.toInt())
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }
}
