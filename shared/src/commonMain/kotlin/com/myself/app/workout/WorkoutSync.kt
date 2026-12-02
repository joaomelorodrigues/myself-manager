package com.myself.app.workout

import com.myself.app.migration.WORKOUT_NAS_RENAME
import com.myself.app.migration.legacyNasFiles
import com.myself.app.modules.ModuleNas
import com.myself.app.modules.withModuleNas
import com.myself.app.nas.NamedBytes
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.sync.SyncOutcome
import com.myself.app.watch.WatchLink
import kotlin.coroutines.cancellation.CancellationException

/** Workout's folder on the NAS, below the base folder: one `workout_*.json` per session. */
const val WORKOUT_FOLDER = "Workouts"

/**
 * Workout on the NAS: its sessions go up as they finish and with every sync, and come back to a
 * phone that has none. A sync also refreshes the watch's copy of the plan.
 */
object WorkoutNas : ModuleNas {
    override val renames = listOf(WORKOUT_NAS_RENAME)

    override suspend fun sync(context: PlatformContext, kind: String, backfillDays: Int?): SyncOutcome? {
        // A session that does not go up now stays pending for the next sync.
        val sent = try {
            uploadPendingWorkouts(context)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
        // The watch's copy of the plan follows the calendar (week, suggestion), even with the app closed.
        WatchLink.planChanged(context)
        return if (sent == 0) null else SyncOutcome(success = true, retry = false, message = "Workouts uploaded: $sent.")
    }
}

/** Sends the finished sessions not on the NAS yet; how many went. None while Workout is off. */
suspend fun uploadPendingWorkouts(context: PlatformContext): Int {
    val store = WorkoutStore(context.filesPath)
    val pending = store.pending()
    if (pending.isEmpty()) return 0
    return withModuleNas(context, WorkoutModule, WORKOUT_FOLDER) { session ->
        var sent = 0
        for (item in pending) {
            val result = session.upload(NamedBytes(item.fileName(), item.encode().encodeToByteArray()))
            if (result.success) {
                store.save(item.copy(uploaded = true))
                sent += 1
            }
        }
        sent
    } ?: 0
}

/**
 * Pulls the workouts on the NAS when this phone has no local sessions yet: `workout_*.json`, and
 * any still under an older name or in the older folder (read first, so the newer copy wins).
 */
suspend fun restoreWorkouts(context: PlatformContext): Int {
    val store = WorkoutStore(context.filesPath)
    if (store.list().isNotEmpty()) return 0
    // At the base folder, so the older folder is read too.
    return withModuleNas(context, WorkoutModule, folder = null) { session ->
        val restored = mutableSetOf<String>()
        val current = session.listNames(WORKOUT_FOLDER)
            .filter { it.startsWith(WORKOUT_FILE_PREFIX) && it.endsWith(".json") }
            .map { "$WORKOUT_FOLDER/$it" }
        val paths = legacyNasFiles(session, WORKOUT_NAS_RENAME).filter { it.endsWith(".json") } + current
        for (path in paths) {
            val parsed = decodeWorkoutSession(session.download(path)).copy(uploaded = true)
            store.save(parsed)
            restored += parsed.fileName()
        }
        restored.size
    } ?: 0
}
