package com.myselfmanager.app.vitals

import com.myselfmanager.app.backfill.BackfillCursor
import com.myselfmanager.app.backfill.BackfillCursorStore
import com.myselfmanager.app.backfill.DayUpload
import com.myselfmanager.app.backfill.HistoryBackfill
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.health.HealthGateway
import com.myselfmanager.app.health.HealthPermissionException
import com.myselfmanager.app.modules.moduleSwitches
import com.myselfmanager.app.modules.moduleProblems
import com.myselfmanager.app.sync.simpleMessage
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isIos
import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.server.ServerRefused
import com.myselfmanager.app.server.ServerUnreachable
import com.myselfmanager.app.server.SignInNeeded
import com.myselfmanager.app.server.serverClient
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.store.SyncLogEntry
import com.myselfmanager.app.sync.HistoryProgress
import com.myselfmanager.app.sync.SyncOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlin.time.Clock

/**
 * The full history: from the earliest health record through yesterday, one Lisbon day at a time,
 * resuming from the cursor in `backfill-cursor.json`. Each day goes to Health's queue for the
 * server, and the queue goes up every [SEND_EVERY] days, so a long history never waits whole on
 * the phone. Days handed over already (by a sync or an earlier run) are not read
 * again; yesterday and the days still pending always are.
 *
 * Android runs it inside `HistoryBackfillWorker` (a foreground WorkManager job, since
 * Health Connect throttles background reads). iOS runs it while the app is open and
 * picks up from the cursor next time. Nothing while Health is off or no one is signed in to its server.
 */
class HistoryBackfillRunner(private val context: PlatformContext) {
    private val switches = context.moduleSwitches()
    private val problems = context.moduleProblems()
    private val gateway: HealthGateway = HealthServer.gateway(context)
    private val store = LocalHealthStore(context.filesPath)

    /** Runs or resumes the full-history backfill from the cursor. retry=true means "try again later". */
    suspend fun run(onProgress: suspend (HistoryProgress) -> Unit = {}): SyncOutcome = withContext(Dispatchers.IO) {
        val at = LisbonTime.format(Clock.System.now())
        try {
            runBackfill(at, onProgress)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val message = simpleMessage(e.message)
            problems.set(VitalsModule.id, message)
            store.appendLog(SyncLogEntry(at, KIND, false, message, module = VitalsModule.title))
            SyncOutcome(success = false, retry = false, message = message)
        }
    }

    private suspend fun runBackfill(at: String, onProgress: suspend (HistoryProgress) -> Unit): SyncOutcome {
        // Turned off since it was asked for: the cursor waits.
        if (!switches.isOn(VitalsModule.id)) {
            return stopped(at, "Health is off. Turn it on in Settings → Modules to send its history.")
        }
        if (context.serverClient(VitalsModule) == null) {
            return stopped(at, "Sign in to the server in Health's settings to send its history.")
        }
        if (!HealthConsent.given(context)) return stopped(at, HealthConsent.NEEDED)
        if (!gateway.isAvailable()) {
            return stopped(at, storeUnavailableMessage(gateway, android = "Health Connect is not available. Install or update it, then allow past data."))
        }
        if (!gateway.historyFeatureAvailable()) {
            return stopped(
                at,
                if (isIos) {
                    "${gateway.storeName} cannot read past data on this device."
                } else {
                    "This Health Connect version does not offer past-data reads, so history stays limited to about 30 days before the first permission grant."
                },
            )
        }
        if (!gateway.access().historyGranted) {
            return stopped(
                at,
                "Health Connect limits reads to about 30 days before the first permission grant. " +
                    "Allow past data for Myself Manager, then run All history again.",
            )
        }
        val scan = try {
            gateway.findEarliest()
        } catch (e: HealthPermissionException) {
            return stopped(at, e.message ?: "Health Connect permission denied.")
        }
        val queue = HealthServer.records.queue(context)
        queueLeftovers(store, queue, at)
        var waiting = 0
        val sizes = mutableMapOf<LocalDate, Long>()
        val backfill = HistoryBackfill(
            cursors = object : BackfillCursorStore {
                override fun load() = store.readBackfill()
                override fun save(cursor: BackfillCursor) = store.writeBackfill(cursor)
            },
            readDay = { date, types -> gateway.readDay(date, Clock.System.now(), types) },
            upload = upload@{ date, body ->
                queue.add(listOf(dayEntry(date, body)))
                sizes[date] = body.length.toLong()
                waiting += 1
                if (waiting >= SEND_EVERY) {
                    send()?.let { return@upload it }
                    waiting = 0
                }
                DayUpload(success = true)
            },
            onUploaded = { date -> store.markUploaded(date, at, sizes.remove(date) ?: 0L) },
            sentDays = sentDays(store),
            pendingDays = store.pendingDates(),
            onProgress = { progress ->
                onProgress(
                    HistoryProgress(
                        currentDate = progress.currentDate,
                        doneDays = progress.doneDays,
                        totalDays = progress.totalDays,
                        uploaded = progress.uploaded,
                        emptyDays = progress.emptyDays,
                        alreadySent = progress.alreadySent,
                    ),
                )
            },
            allTypes = gateway.recordTypeNames.toSet(),
        )
        val result = backfill.run(scan, LisbonTime.today().minusDays(1), at)
        // What is left goes up now; out of reach, it waits on the phone for the next sync.
        val left = if (result.success) send() else null
        val message = listOfNotNull(result.message, left?.error).joinToString(" ")
        val finishedClean = result.success && left == null && !result.retry && result.cursor.errorCount == 0
        val retry = result.retry || left?.transient == true
        when {
            finishedClean -> problems.worked(VitalsModule.id, at)
            // Paused (out of reach, or Health Connect's limit): it carries on by itself.
            retry -> Unit
            else -> problems.set(VitalsModule.id, "Some days of your history aren't on the server. Run All history again.")
        }
        store.appendLog(SyncLogEntry(at, KIND, finishedClean, message, module = VitalsModule.title))
        return SyncOutcome(success = result.success && left == null && !result.retry, retry = retry, message = message)
    }

    /** What waits goes up now; null when it did, or why it didn't. */
    private suspend fun send(): DayUpload? = try {
        if (context.serverClient(VitalsModule) == null) {
            DayUpload(success = false, transient = false, error = "Signed out of the server. Sign in again in Health's settings.")
        } else {
            HealthServer.records.syncNow(context)
            null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: ServerUnreachable) {
        DayUpload(success = false, transient = true, error = "It waits on the phone: ${e.message}")
    } catch (e: SignInNeeded) {
        DayUpload(success = false, transient = false, error = e.message ?: "Sign in to the server again.")
    } catch (e: ServerRefused) {
        DayUpload(success = false, transient = false, error = e.message)
    }

    /** Ends a run that couldn't start: why, on Health's card and in its line of the log. */
    private fun stopped(at: String, message: String): SyncOutcome {
        val clean = simpleMessage(message)
        problems.set(VitalsModule.id, clean)
        store.appendLog(SyncLogEntry(at, KIND, false, clean, module = VitalsModule.title))
        return SyncOutcome(success = false, retry = false, message = clean)
    }

    private companion object {
        const val KIND = "history"

        /** Days queued before they go up together. */
        const val SEND_EVERY = 60
    }
}
