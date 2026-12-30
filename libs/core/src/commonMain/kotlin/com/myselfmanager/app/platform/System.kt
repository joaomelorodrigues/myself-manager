package com.myselfmanager.app.platform

/*
 * System services and settings screens. Each call is a no-op where the platform has
 * nothing equivalent (iOS has no battery-optimisation or exact-alarm settings).
 */

/** Short haptic tick. Android: one-shot vibration of [millis]. iOS: light impact. */
expect fun PlatformContext.vibrate(millis: Long)

/** Android: the app is exempt from battery optimisation. iOS: always true. */
expect fun PlatformContext.batteryUnrestricted(): Boolean

/** Whether the platform shows a battery-optimisation setting worth asking about. */
expect val hasBatteryOptimization: Boolean

expect fun openBatteryOptimizationSettings(context: PlatformContext)

/** Health Connect settings / the Health app. */
expect fun openHealthSettings(context: PlatformContext)

/** Play Store page for Health Connect. iOS: the Health app. */
expect fun openHealthInstall(context: PlatformContext)

/** The app's notification settings. */
expect fun openNotificationSettings(context: PlatformContext)

/** Whether notifications are currently allowed for the app. */
expect fun notificationsEnabled(context: PlatformContext): Boolean

/** Android 12+: "Alarms & reminders". iOS: not a thing, always true. */
expect fun canScheduleExactAlarms(context: PlatformContext): Boolean

/** Whether the platform has an exact-alarm permission at all. */
expect val hasExactAlarmSetting: Boolean

expect fun openExactAlarmSettings(context: PlatformContext)

/** Opens `tel:`, `mailto:` or web links. */
expect fun openUri(context: PlatformContext, uri: String)

/** The system's share sheet with [text] (an invite's link), [title] above it where the platform shows one. */
expect fun shareText(context: PlatformContext, text: String, title: String? = null)
