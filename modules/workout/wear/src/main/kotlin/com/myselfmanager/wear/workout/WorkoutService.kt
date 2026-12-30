package com.myselfmanager.wear.workout

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status

/**
 * A foreground service for as long as a workout is in progress. It keeps the process (and so the
 * rest timer) alive with the screen off, and shows the workout as an ongoing
 * activity: an icon on the watch face that brings the app back.
 */
class WorkoutService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        WorkoutEngine.init(this)
        val workout = WorkoutEngine.workout.value
        val notification = notification(this, workout)
        shown = workout?.let(::summary)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        running = true
        if (workout == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            running = false
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        shown = null
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "workout"
        private const val NOTIFICATION_ID = 7
        private var running = false
        /** What the notification says now: kg and reps don't change it, so the bezel doesn't post. */
        private var shown: String? = null

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, WorkoutService::class.java)) }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WorkoutService::class.java))
            running = false
            shown = null
        }

        /** Shows the workout's progress in the notification and on the watch face, when it changed. */
        fun refresh(context: Context) {
            if (!running) return
            val workout = WorkoutEngine.workout.value ?: return
            val summary = summary(workout)
            if (summary == shown) return
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(context, workout))
            shown = summary
        }

        private fun summary(workout: Workout) = "${workout.dayLabel} · ${workout.statusLine()}"

        private fun notification(context: Context, workout: Workout?): Notification {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Workout in progress", NotificationManager.IMPORTANCE_LOW))
            if (manager.getNotificationChannel(LegacyNames.WORKOUT_CHANNEL) != null) manager.deleteNotificationChannel(LegacyNames.WORKOUT_CHANNEL)
            val open = PendingIntent.getActivity(
                context,
                0,
                // The app's own screen: this module does not know the activity that hosts it.
                checkNotNull(context.packageManager.getLaunchIntentForPackage(context.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val title = workout?.dayLabel ?: "Workout"
            val text = workout?.statusLine() ?: "Workout in progress"
            val builder = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_nav_workout)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setOngoing(true)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_WORKOUT)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            val status = Status.Builder()
                .addTemplate("#text#")
                .addPart("text", Status.TextPart("$title · $text"))
                .build()
            OngoingActivity.Builder(context, NOTIFICATION_ID, builder)
                .setStaticIcon(R.drawable.ic_nav_workout)
                .setTouchIntent(open)
                .setStatus(status)
                .build()
                .apply(context)
            return builder.build()
        }
    }
}

/** "Bench press · 2/3", "Rest", "All done". */
fun Workout.statusLine(): String {
    if (allDone) return "All done"
    if (rest != null) return "Rest"
    val exercise = exercise ?: return "Workout"
    val set = (exercise.nextSet ?: exercise.sets.lastIndex) + 1
    return "${exercise.info.name} · $set/${exercise.sets.size}"
}
