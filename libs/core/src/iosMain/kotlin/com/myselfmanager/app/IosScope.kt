package com.myselfmanager.app

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSLog
import kotlin.time.Duration.Companion.seconds

/**
 * App-wide scope for work that outlives a screen: syncs, background tasks and events
 * coming from system callbacks. Runs on the main thread; the runners switch to IO.
 *
 * An uncaught exception in a Kotlin/Native coroutine would terminate the app, so it
 * is logged here instead.
 */
internal val iosAppScope: CoroutineScope = CoroutineScope(
    SupervisorJob() + Dispatchers.Main + CoroutineExceptionHandler { _, error ->
        NSLog("Myself Manager: %@", error.toString())
    },
)

/**
 * Emits once somebody listens (for up to 15 s). A notification tap or a HealthKit
 * callback can arrive before the Compose screen collects the flow, for example
 * when the app is cold-started from a notification.
 */
fun MutableSharedFlow<Unit>.emitWhenObserved() {
    iosAppScope.launch {
        withTimeoutOrNull(15.seconds) { subscriptionCount.first { it > 0 } }
        emit(Unit)
    }
}

/** Runs [block] and logs instead of crashing: Kotlin exceptions must not reach UIKit callbacks. */
inline fun safely(what: String, block: () -> Unit) {
    try {
        block()
    } catch (error: Throwable) {
        NSLog("Myself Manager: %@ failed: %@", what, error.toString())
    }
}
