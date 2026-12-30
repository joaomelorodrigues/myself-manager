package com.myselfmanager.app

import androidx.compose.ui.window.ComposeUIViewController
import com.myselfmanager.app.health.HealthKitGateway
import com.myselfmanager.app.notify.AppVisibility
import com.myselfmanager.app.notify.NotificationDelegate
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.refreshNotificationState
import com.myselfmanager.app.sync.SyncScheduler
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.ui.MyselfManagerApp
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIApplicationWillResignActiveNotification
import platform.UIKit.UIViewController
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionBadge
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNUserNotificationCenter

/** The whole Compose app. Swift: `MainViewControllerKt.MainViewController()`. */
fun MainViewController(): UIViewController = ComposeUIViewController {
    MyselfManagerApp(onRequestHealthAccess = { HealthKitGateway.shared.requestAuthorization() })
}

/**
 * App start-up for iOS, the counterpart of Android's `HealthSyncApp` and `MainActivity`.
 * Swift: `IosApp.shared.onLaunch()` from the SwiftUI `App.init()`.
 */
object IosApp {
    private var launched = false

    /** Keeps the NotificationCenter observers alive. */
    private val observers = mutableListOf<Any>()

    /**
     * Runs before the app finishes launching: background-task handlers and the
     * notification delegate must be in place by then, or iOS drops the launch that
     * brought the app up (a background refresh, a notification tap).
     */
    fun onLaunch() {
        if (launched) return
        launched = true
        // Everything below asks for the modules.
        installModules()
        val context = PlatformContext.INSTANCE
        safely("register background tasks") { SyncScheduler.registerBackgroundTasks() }
        NotificationDelegate.install()
        askForNotifications()
        safely("schedule periodic sync") { SyncScheduler.ensurePeriodic(context) }
        safely("reschedule reminders") { ReminderScheduler.reschedule(context) }
        observeAppState(context)
    }

    /** A link that opened the app: an invite's goes to [AppEvents.join]. Swift: `.onOpenURL`. */
    fun open(url: String) {
        AppEvents.open(url)
    }

    /** Like Android 13's notification prompt on first start; iOS only asks once. */
    private fun askForNotifications() {
        UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
            UNAuthorizationOptionAlert or UNAuthorizationOptionSound or UNAuthorizationOptionBadge,
        ) { _, _ -> refreshNotificationState() }
    }

    /** Android's onResume / onPause. */
    private fun observeAppState(context: PlatformContext) {
        val center = NSNotificationCenter.defaultCenter
        val main = NSOperationQueue.mainQueue
        observers += center.addObserverForName(UIApplicationDidBecomeActiveNotification, null, main) { _ ->
            AppVisibility.visible = true
            // Delivered reminders do not run app code on iOS, so the next ones are planned here.
            safely("reschedule reminders") { ReminderScheduler.reschedule(context) }
            safely("schedule periodic sync") { SyncScheduler.ensurePeriodic(context) }
            AppEvents.refresh.emitWhenObserved()
        }
        observers += center.addObserverForName(UIApplicationWillResignActiveNotification, null, main) { _ ->
            AppVisibility.visible = false
        }
    }
}
