package com.myself.app.vitals

import com.myself.app.backfill.BackfillCursor
import com.myself.app.backfill.BackfillCursorStore
import com.myself.app.backfill.DayUpload
import com.myself.app.backfill.HistoryBackfill
import com.myself.app.export.LisbonTime
import com.myself.app.export.healthFileName
import com.myself.app.health.HealthGateway
import com.myself.app.health.HealthPermissionException
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasProblems
import com.myself.app.nas.simpleMessage
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isIos
import com.myself.app.platform.minusDays
import com.myself.app.server.ServerRefused
import com.myself.app.server.ServerUnreachable
import com.myself.app.server.SignInNeeded
import com.myself.app.server.serverClient
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.SyncLogEntry
import com.myself.app.sync.HistoryProgress
import com.myself.app.sync.SyncOutcome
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
 * the phone. Days handed over already (by a sync, an earlier run, or from the NAS) are not read
 * again; yesterday and the days still pending always are.
 *
 * Android runs it inside `HistoryBackfillWorker` (a foreground WorkManager job, since
 * Health Connect throttles background reads). iOS runs it while the app is open and
 * picks up from the cursor next time. Nothing while Health is off or no one is signed in to its server.
 */
class HistoryBackfillRunner(private val context: PlatformContext) {
    private val switches = context.moduleSwitches()
    private val problems = context.nasProblems()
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
            return done(at, false, false, "Health is off. Turn it on in Settings → Modules to send its history.")
        }
        if (context.serverClient(VitalsModule) == null) {
            return done(at, false, false, "Sign in to the server in Health's settings to send its history.")
        }
        if (!gateway.isAvailable()) {
            return done(
                at,
                false,
                false,
                storeUnavailableMessage(gateway, android = "Health Connect is not available. Install or update it, then allow past data."),
            )
        }
        if (!gateway.historyFeatureAvailable()) {
            return done(
                at,
                false,
                false,
                if (isIos) {
                    "${gateway.storeName} cannot read past data on this device."
                } else {
                    "This Health Connect version does not offer past-data reads, so history stays limited to about 30 days before the first permission grant."
                },
            )
        }
        if (!gateway.access().historyGranted) {
            return done(
                at,
                false,
                false,
                "Health Connect limits reads to about 30 days before the first permission grant. " +
                    "Allow past data for Myself, then run All history again.",
            )
        }
        val scan = try {
            gateway.findEarliest()
        } catch (e: HealthPermissionException) {
            return done(at, false, false, e.message ?: "Health Connect permission denied.")
        }
        val queue = HealthServer.records.queue(context)
        var waiting = 0
        val sizes = mutableMapOf<LocalDate, Long>()
        val backfill = HistoryBackfill(
            cursors = object : BackfillCursorStore {
                override fun load() = store.readBackfill()
                override fun save(cursor: BackfillCursor) = store.writeBackfill(cursor)
            },
            readDay = { date, types -> gateway.readDay(date, Clock.System.now(), types) },
            upload = upload@{ name, bytes ->
                // The run's summary is for its own line, not the server's.
                val date = runCatching { LocalDate.parse(name.removePrefix("health_").removeSuffix(".json")) }.getOrNull()
                if (date == null || name != healthFileName(date)) return@upload DayUpload(success = true)
                queue.add(listOf(dayEntry(date, bytes.decodeToString())))
                sizes[date] = bytes.size.toLong()
                waiting += 1
                if (waiting >= SEND_EVERY) {
                    send()?.let { return@upload it }
                    waiting = 0
                }
                DayUpload(success = true)
            },
            onUploaded = { date -> store.markUploaded(date, at, sizes.remove(date) ?: 0L) },
            nasNames = sentNames(store),
            pendingDays = store.pendingDates(),
            onProgress = { progress ->
                onProgress(
                    HistoryProgress(
                        currentDate = progress.currentDate,
                        doneDays = progress.doneDays,
                        totalDays = progress.totalDays,
                        uploaded = progress.uploaded,
                        emptyDays = progress.emptyDays,
                        alreadyOnNas = progress.alreadyOnNas,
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
    private fun done(at: String, success: Boolean, retry: Boolean, message: String): SyncOutcome {
        val clean = simpleMessage(message)
        if (success) problems.worked(VitalsModule.id, at) else problems.set(VitalsModule.id, clean)
        store.appendLog(SyncLogEntry(at, KIND, success, clean, module = VitalsModule.title))
        return SyncOutcome(success, retry, clean)
    }

    private companion object {
        const val KIND = "history"

        /** Days queued before they go up together. */
        const val SEND_EVERY = 60
    }
}
