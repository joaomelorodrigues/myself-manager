package com.myselfmanager.app.platform

import platform.Foundation.NSURL
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIImpactFeedbackGenerator
import platform.UIKit.UIImpactFeedbackStyle
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun PlatformContext.vibrate(millis: Long) {
    onMain {
        val style = if (millis >= 40) UIImpactFeedbackStyle.UIImpactFeedbackStyleMedium else UIImpactFeedbackStyle.UIImpactFeedbackStyleLight
        UIImpactFeedbackGenerator(style = style).impactOccurred()
    }
}

actual fun PlatformContext.batteryUnrestricted(): Boolean = true

actual val hasBatteryOptimization: Boolean = false

actual fun openBatteryOptimizationSettings(context: PlatformContext) = Unit

/** Opens the Health app. */
actual fun openHealthSettings(context: PlatformContext) {
    openUrl("x-apple-health://")
}

actual fun openHealthInstall(context: PlatformContext) {
    openUrl("x-apple-health://")
}

actual fun openNotificationSettings(context: PlatformContext) {
    openUrl(UIApplicationOpenNotificationSettingsURLString)
}

/** Last answer from `UNUserNotificationCenter`; refreshed on every call. */
private var notificationsAllowed = true

actual fun notificationsEnabled(context: PlatformContext): Boolean {
    refreshNotificationState()
    return notificationsAllowed
}

fun refreshNotificationState(onDone: ((Boolean) -> Unit)? = null) {
    UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
        val status = settings?.authorizationStatus
        val allowed = status == UNAuthorizationStatusAuthorized ||
            status == UNAuthorizationStatusProvisional ||
            status == UNAuthorizationStatusEphemeral
        notificationsAllowed = allowed
        onDone?.let { callback -> onMain { callback(allowed) } }
    }
}

actual fun canScheduleExactAlarms(context: PlatformContext): Boolean = true

actual val hasExactAlarmSetting: Boolean = false

actual fun openExactAlarmSettings(context: PlatformContext) = Unit

actual fun openUri(context: PlatformContext, uri: String) {
    openUrl(uri)
}

/** Opens app settings when [url] cannot be opened. */
internal fun openUrl(url: String) {
    onMain {
        val app = UIApplication.sharedApplication
        val target = NSURL.URLWithString(url) ?: NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return@onMain
        app.openURL(target, options = emptyMap<Any?, Any>(), completionHandler = null)
    }
}

fun onMain(block: () -> Unit) {
    dispatch_async(dispatch_get_main_queue()) { block() }
}

actual fun shareText(context: PlatformContext, text: String, title: String?) {
    onMain {
        val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
        topViewController()?.presentViewController(sheet, animated = true, completion = null)
    }
}
