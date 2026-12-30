package com.myselfmanager.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.graphics.toArgb
import androidx.core.app.NotificationCompat
import com.myselfmanager.app.migration.LEGACY_CHANNEL_IDS
import com.myselfmanager.app.migration.REMOVED_CHANNEL_IDS
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.settings.AccentChoice
import com.myselfmanager.app.core.R

actual object Notifier {
    const val EXTRA_OPEN_WORKOUT = "open_workout"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = context.getSystemService(NotificationManager::class.java)
        NoticeChannel.entries.forEach { channel ->
            val created = NotificationChannel(channel.id, channel.label, NotificationManager.IMPORTANCE_DEFAULT)
            created.description = channel.description
            manager.createNotificationChannel(created)
        }
        // The channels of an older version, under their old ids (otherwise each one shows twice in
        // Settings), and those of a module no longer in the app.
        (LEGACY_CHANNEL_IDS + REMOVED_CHANNEL_IDS).forEach { id -> if (manager.getNotificationChannel(id) != null) manager.deleteNotificationChannel(id) }
    }

    actual fun show(
        context: PlatformContext,
        id: Int,
        title: String,
        text: String,
        openWorkout: Boolean,
        channel: NoticeChannel,
    ) {
        ensure(context)
        val intent = launchIntent(context).apply {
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
            .setColor(AccentChoice.read(context).main.toArgb())
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(id, notification)
    }

    /**
     * MainActivity lives in the app module, so it is found through the launcher entry.
     * Only its component is kept, like the explicit `Intent(context, MainActivity::class.java)`
     * used before the move.
     */
    private fun launchIntent(context: Context): Intent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
        val component = launch?.component
        return if (component != null) Intent().setComponent(component) else launch ?: Intent()
    }
}
