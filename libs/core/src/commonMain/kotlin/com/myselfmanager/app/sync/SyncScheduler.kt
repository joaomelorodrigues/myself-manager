package com.myselfmanager.app.sync

import com.myselfmanager.app.platform.PlatformContext
import kotlinx.coroutines.flow.Flow

/** What background sync work is doing right now. */
data class SyncActivity(
    /** A manual, backfill or scheduled sync is queued or running. */
    val syncing: Boolean = false,
    /** The full-history backfill is queued or running. */
    val backingUp: Boolean = false,
)

/**
 * Background sync.
 *
 * Android: WorkManager — every 6 hours, daily around 06:00 Lisbon, one-off runs, and the
 * full-history backfill as an expedited foreground job.
 *
 * iOS: one-off runs start at once while the app is open (with a background-task
 * extension so a short sync can finish after the app is closed). Periodic runs are
 * `BGAppRefreshTask` requests: iOS decides when they run and does not guarantee the
 * 6-hour or 06:00 schedule. The full-history backfill runs while the app is open and
 * resumes from its cursor next time.
 */
expect object SyncScheduler {
    /** Schedules the periodic runs. Safe to call on every launch. */
    fun ensurePeriodic(context: PlatformContext)

    /** One run of `SyncRunner` with this [kind] ("manual", "backfill", …). */
    fun enqueue(context: PlatformContext, kind: String, backfillDays: Int = 0)

    /** Starts or resumes the full-history backfill. */
    fun enqueueHistory(context: PlatformContext)

    /** Emits whenever the queued/running state changes. */
    fun activity(context: PlatformContext): Flow<SyncActivity>
}
