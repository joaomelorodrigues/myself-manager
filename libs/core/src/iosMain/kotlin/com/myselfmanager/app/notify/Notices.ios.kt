package com.myselfmanager.app.notify

import com.myselfmanager.app.emitWhenObserved
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.currentTimeMillis
import com.myselfmanager.app.safely
import com.myselfmanager.app.ui.AppEvents
import platform.Foundation.NSNumber
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/** `userInfo` key: tapping the notification opens the workout. */
private const val OPEN_WORKOUT = "open_workout"

/** Identifier prefix of immediate notices; reminders use their action (`ReminderKind.action`). */
private const val NOTICE_PREFIX = "notice-"

private val center: UNUserNotificationCenter get() = UNUserNotificationCenter.currentNotificationCenter()

/** The channel becomes the thread, so Notification Center groups Workout, Mind, … like Android channels. */
private fun content(title: String, body: String, channel: NoticeChannel, openWorkout: Boolean) =
    UNMutableNotificationContent().apply {
        setTitle(title)
        setBody(body)
        setSound(UNNotificationSound.defaultSound())
        setThreadIdentifier(channel.id)
        if (openWorkout) setUserInfo(mapOf<Any?, Any>(OPEN_WORKOUT to true))
    }

actual object Notifier {
    /** Shows it now. The same [id] replaces the earlier notification, like Android's `notify(id)`. */
    actual fun show(
        context: PlatformContext,
        id: Int,
        title: String,
        text: String,
        openWorkout: Boolean,
        channel: NoticeChannel,
    ) {
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = "$NOTICE_PREFIX$id",
            content = content(title, text, channel, openWorkout),
            trigger = null,
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
    }
}

/**
 * Reminders are pending `UNNotificationRequest`s keyed by [ReminderAlarm.action]: adding
 * one with the same key replaces the old one. iOS shows them without running app code,
 * so `IosApp` reschedules on launch, on every foreground and on background refreshes.
 */
actual object ReminderAlarms {
    actual fun schedule(context: PlatformContext, alarm: ReminderAlarm) {
        // A time in the past fires straight away, as AlarmManager does; iOS needs a positive interval.
        val seconds = ((alarm.atMillis - currentTimeMillis()) / 1000.0).coerceAtLeast(1.0)
        val request = UNNotificationRequest.requestWithIdentifier(
            identifier = alarm.action,
            content = content(alarm.title, alarm.body, alarm.channel, alarm.openWorkout),
            trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false),
        )
        center.addNotificationRequest(request, withCompletionHandler = null)
    }

    actual fun cancel(context: PlatformContext, action: String, request: Int) {
        center.removePendingNotificationRequestsWithIdentifiers(listOf(action))
    }
}

/**
 * Shows notifications while the app is in front (iOS hides them by default) and turns a
 * tap on a workout notification into [AppEvents.openWorkout].
 *
 * `UNUserNotificationCenter.delegate` is weak, so the one instance is kept in
 * [notificationDelegate] for the whole process. (Kotlin/Native can't declare an
 * Objective-C subclass as an `object` or give its companion fields.)
 */
object NotificationDelegate {
    /** Must run before the app finishes launching, so a tap that launched the app is delivered. */
    fun install() {
        center.delegate = notificationDelegate
    }
}

private val notificationDelegate by lazy { NotificationCenterDelegate() }

private class NotificationCenterDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        val id = willPresentNotification.request.identifier
        val kind = ReminderScheduler.kind(id)
        if (kind?.quietWhileOpen == true && AppVisibility.visible) {
            // On screen, its module already says it: the rest countdown and a short vibration (as on Android).
            withCompletionHandler(0uL)
            return
        }
        if (!id.startsWith(NOTICE_PREFIX) && kind?.planned != false) {
            // A reminder just fired: schedule its next occurrence, as Android's ReminderReceiver does.
            safely("reschedule reminders") { ReminderScheduler.reschedule(PlatformContext.INSTANCE) }
        }
        withCompletionHandler(
            UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound,
        )
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        val flag = didReceiveNotificationResponse.notification.request.content.userInfo[OPEN_WORKOUT]
        val openWorkout = flag == true || (flag as? NSNumber)?.boolValue == true
        if (openWorkout) AppEvents.openWorkout.emitWhenObserved()
        withCompletionHandler()
    }
}
