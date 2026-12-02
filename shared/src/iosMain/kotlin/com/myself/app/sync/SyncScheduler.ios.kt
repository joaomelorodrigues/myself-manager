package com.myself.app.sync

import com.myself.app.iosAppScope
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.Notifier
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.onMain
import com.myself.app.safely
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.vitals.HistoryBackfillRunner
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGProcessingTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskRequest
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSDate
import platform.Foundation.dateWithTimeIntervalSinceNow
import platform.UIKit.UIApplication
import platform.UIKit.UIBackgroundTaskInvalid
import kotlin.concurrent.atomics.AtomicBoolean

/**
 * iOS background sync.
 *
 * - [enqueue] and [enqueueHistory] start at once in the app-wide scope, with a
 *   `beginBackgroundTask` extension so a short sync can finish after the app is closed.
 * - [ensurePeriodic] asks for a `BGAppRefreshTask` ([REFRESH_TASK]) no sooner than 6 h
 *   from now. iOS decides when (or whether) it runs.
 * - The history backfill also queues a `BGProcessingTask` ([HISTORY_TASK]) so it can
 *   continue from its cursor after iOS stops the app.
 *
 * Every background run also reschedules reminders, because iOS shows them without
 * running app code. HealthKit cannot be read while the iPhone is locked, so background
 * runs wait for protected data instead of recording an empty day.
 */
actual object SyncScheduler {
    /** Both identifiers are listed in `BGTaskSchedulerPermittedIdentifiers` (iosApp/Info.plist). */
    const val REFRESH_TASK = "com.myself.app.sync"
    const val HISTORY_TASK = "com.myself.app.history"

    private const val PERIODIC_SECONDS = 6 * 3600.0
    private const val NAS_ALERT_ID = 24

    private val state = MutableStateFlow(SyncActivity())

    // Touched on the main thread only.
    private var syncJob: Deferred<SyncOutcome>? = null
    private var historyJob: Deferred<SyncOutcome>? = null
    private var registered = false

    actual fun ensurePeriodic(context: PlatformContext) {
        // Like WorkManager's KEEP: a refresh already queued keeps its date.
        BGTaskScheduler.sharedScheduler.getPendingTaskRequestsWithCompletionHandler { pending ->
            val queued = pending.orEmpty().any { (it as? BGTaskRequest)?.identifier == REFRESH_TASK }
            if (!queued) submitRefresh()
        }
    }

    /** Replaces a sync that is still running, like WorkManager's REPLACE on Android. */
    actual fun enqueue(context: PlatformContext, kind: String, backfillDays: Int) {
        onMain {
            syncJob?.cancel()
            startSync(context, kind, backfillDays.takeIf { it > 0 })
        }
    }

    /** Starts the full-history backfill, or leaves the running one alone (KEEP). */
    actual fun enqueueHistory(context: PlatformContext) {
        submitHistory()
        onMain {
            if (historyJob?.isActive != true) startHistory(context)
        }
    }

    actual fun activity(context: PlatformContext): Flow<SyncActivity> = state.asStateFlow()

    /**
     * Registers the launch handlers for [REFRESH_TASK] and [HISTORY_TASK]. Must run
     * before the app finishes launching (`IosApp.onLaunch`), and only once: iOS throws
     * on a second registration.
     */
    fun registerBackgroundTasks() {
        if (registered) return
        registered = true
        val scheduler = BGTaskScheduler.sharedScheduler
        scheduler.registerForTaskWithIdentifier(REFRESH_TASK, usingQueue = null) { task ->
            if (task != null) onRefreshTask(task)
        }
        scheduler.registerForTaskWithIdentifier(HISTORY_TASK, usingQueue = null) { task ->
            if (task != null) onHistoryTask(task)
        }
    }

    // Running

    /** Main thread only. Becomes [syncJob]. */
    private fun startSync(context: PlatformContext, kind: String, backfillDays: Int?): Deferred<SyncOutcome> {
        val work = withBackgroundTime("Myself sync") { runSync(context, kind, backfillDays) }
        syncJob = work
        work.invokeOnCompletion { onMain(::publish) }
        publish()
        return work
    }

    /**
     * One sync, then the same "The NAS needs you" notice as Android's `SyncWorker`:
     * only when a new NAS problem appeared during this run. A run that failed because
     * the iPhone got locked is not a NAS problem, so it stays quiet.
     */
    private suspend fun runSync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome {
        val before = nasAlertNow(context)
        val outcome = SyncRunner(context).run(kind, backfillDays)
        val after = nasAlertNow(context)
        val unlocked = UIApplication.sharedApplication.isProtectedDataAvailable()
        if (unlocked && shouldNotifyNas(before, after) && ReminderPrefs.nasEnabled(context)) {
            Notifier.show(
                context,
                NAS_ALERT_ID,
                "The NAS needs you",
                "$after Open Settings to fix it.",
                openWorkout = false,
                channel = NoticeChannel.NAS,
            )
        }
        return outcome
    }

    private fun nasAlertNow(context: PlatformContext): String? = runCatching {
        val settings = SettingsRepository(context).get()
        nasAlert(settings.isComplete, LocalHealthStore(context.filesPath).snapshot().lastError, settings.otpNeeded)
    }.getOrNull()

    /** Main thread only. Becomes [historyJob]. */
    private fun startHistory(context: PlatformContext): Deferred<SyncOutcome> {
        val work = withBackgroundTime("Myself history") {
            try {
                val outcome = HistoryBackfillRunner(context).run()
                // Done (or stuck on something the person must fix): nothing to continue later.
                if (outcome.retry) submitHistory() else cancelHistoryRequest()
                outcome
            } catch (e: CancellationException) {
                // iOS stopped the app: continue from the cursor in a processing task.
                submitHistory()
                throw e
            }
        }
        historyJob = work
        work.invokeOnCompletion { onMain(::publish) }
        publish()
        return work
    }

    private fun publish() {
        state.value = SyncActivity(
            syncing = syncJob?.isActive == true,
            backingUp = historyJob?.isActive == true,
        )
    }

    /**
     * Runs [block] in the app scope with `beginBackgroundTask`, so it keeps running for
     * a while after the app leaves the screen. When iOS ends that time the work is
     * cancelled; files stay pending and the next run sends them.
     */
    private fun <T> withBackgroundTime(name: String, block: suspend () -> T): Deferred<T> {
        val app = UIApplication.sharedApplication
        val work = iosAppScope.async(start = CoroutineStart.LAZY) { block() }
        var taskId = UIBackgroundTaskInvalid
        fun end() {
            if (taskId != UIBackgroundTaskInvalid) {
                app.endBackgroundTask(taskId)
                taskId = UIBackgroundTaskInvalid
            }
        }
        taskId = app.beginBackgroundTaskWithName(name) {
            work.cancel()
            end()
        }
        work.invokeOnCompletion { onMain(::end) }
        work.start()
        return work
    }

    // Background tasks

    /** Periodic run: reminders, then a sync (or wait for the one already running). */
    private fun onRefreshTask(task: BGTask) {
        val completion = TaskCompletion(task)
        submitRefresh()
        val context = PlatformContext.INSTANCE
        val work = iosAppScope.launch {
            safely("reschedule reminders") { ReminderScheduler.reschedule(context) }
            if (!UIApplication.sharedApplication.isProtectedDataAvailable()) {
                // Locked iPhone: Apple Health is unreadable. Try again at the next refresh.
                completion.complete(false)
                return@launch
            }
            val running = syncJob?.takeIf { it.isActive } ?: startSync(context, "periodic", null)
            completion.complete(awaitSuccess(running))
        }
        task.expirationHandler = {
            onMain {
                work.cancel()
                syncJob?.cancel()
            }
            completion.complete(false)
        }
    }

    /** Continues the history backfill from its cursor. */
    private fun onHistoryTask(task: BGTask) {
        val completion = TaskCompletion(task)
        val context = PlatformContext.INSTANCE
        val work = iosAppScope.launch {
            if (!UIApplication.sharedApplication.isProtectedDataAvailable()) {
                submitHistory()
                completion.complete(false)
                return@launch
            }
            val running = historyJob?.takeIf { it.isActive } ?: startHistory(context)
            completion.complete(awaitSuccess(running))
        }
        task.expirationHandler = {
            onMain {
                work.cancel()
                historyJob?.cancel()
            }
            completion.complete(false)
        }
    }

    private suspend fun awaitSuccess(work: Deferred<SyncOutcome>): Boolean = try {
        work.await().success
    } catch (_: CancellationException) {
        false
    }

    private fun submitRefresh() {
        val request = BGAppRefreshTaskRequest(identifier = REFRESH_TASK)
        request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(PERIODIC_SECONDS)
        // Fails in the simulator and when Background App Refresh is off; nothing else to do then.
        BGTaskScheduler.sharedScheduler.submitTaskRequest(request, error = null)
    }

    private fun submitHistory() {
        val request = BGProcessingTaskRequest(identifier = HISTORY_TASK)
        request.requiresNetworkConnectivity = true
        request.requiresExternalPower = false
        BGTaskScheduler.sharedScheduler.submitTaskRequest(request, error = null)
    }

    private fun cancelHistoryRequest() {
        BGTaskScheduler.sharedScheduler.cancelTaskRequestWithIdentifier(HISTORY_TASK)
    }

    /** `setTaskCompletedWithSuccess` must be called exactly once, from the work or from expiry. */
    private class TaskCompletion(private val task: BGTask) {
        private val done = AtomicBoolean(false)

        fun complete(success: Boolean) {
            if (done.compareAndSet(false, true)) task.setTaskCompletedWithSuccess(success)
        }
    }
}
