package com.myself.app.workout

import com.myself.app.migration.NasToServer
import com.myself.app.migration.inEnglish
import com.myself.app.migration.OLD_WORKOUT_FILE_PREFIX
import com.myself.app.migration.WORKOUT_NAS_RENAME
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.server.RecordQueue
import com.myself.app.server.RecordServer
import com.myself.app.sharelink.Entry
import com.myself.app.sharelink.EntryChange
import com.myself.app.watch.WatchLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Workout's folder on the NAS, below the base folder, from before the Myself Server: one `workout_*.json` per session, kept as an archive. */
const val WORKOUT_FOLDER = "Workouts"

/** Workout's entries on the Myself Server: a finished session each, `<date>_<day>`. */
const val ENTRY_SESSION = "session"

/**
 * Workout on the Myself Server: each finished session (on the phone or on the watch) goes up to
 * the person's own space, and they all come back to a phone that has none. Its sessions on the NAS
 * are taken there once ([NasToServer]). A sync also refreshes the watch's copy of the plan, which
 * follows the calendar (week, suggestion) even with the app closed.
 */
val WorkoutServer = RecordServer(
    module = { WorkoutModule },
    collections = setOf(ENTRY_SESSION),
    all = { context -> WorkoutStore(context.filesPath).list().filter { it.finishedAt != null }.map { it.entry() } },
    isEmpty = { context -> WorkoutStore(context.filesPath).list().isEmpty() },
    restore = { context, entries ->
        val store = WorkoutStore(context.filesPath)
        entries.sessions().onEach(store::save).size
    },
    before = { context, queue ->
        WatchLink.planChanged(context)
        queuePending(context, queue)
        NasToServer.moveRecords(context, WorkoutModule, listOf(WORKOUT_FOLDER, WORKOUT_NAS_RENAME.old), queue) { _, name, text -> nasSession(name, text) }
    },
    alerts = "Workout sent, and when sending needs you",
)

/**
 * The finished sessions not handed to the server yet (just finished, or come from the watch) wait
 * to go up; each is marked as handed over. How many.
 */
suspend fun queuePending(context: PlatformContext, queue: RecordQueue = WorkoutServer.queue(context)): Int {
    val store = WorkoutStore(context.filesPath)
    val pending = store.pending()
    if (pending.isEmpty()) return 0
    queue.add(pending.map { it.entry() })
    pending.forEach { store.save(it.copy(uploaded = true)) }
    return pending.size
}

private val entryJson = Json { encodeDefaults = true; explicitNulls = false; ignoreUnknownKeys = true }

/** The session as its entry: as on the phone, without whether it was sent. */
internal fun WorkoutSession.entry(): EntryChange {
    val data = entryJson.encodeToJsonElement(WorkoutSession.serializer(), this) as JsonObject
    return EntryChange(ENTRY_SESSION, "${date}_$day", JsonObject(data - "uploaded"))
}

/** Sessions brought back from the server, each as sent. One it can't read is left out. */
internal fun List<Entry>.sessions(): List<WorkoutSession> = mapNotNull { entry ->
    entry.data?.let { runCatching { entryJson.decodeFromJsonElement(WorkoutSession.serializer(), it).inEnglish().copy(uploaded = true) }.getOrNull() }
}

/** A session's file on the NAS (`workout_*.json`, or by its old name), as its entry; none for another file or one not finished. */
internal fun nasSession(name: String, text: String): List<EntryChange> {
    if (!name.startsWith(WORKOUT_FILE_PREFIX) && !name.startsWith(OLD_WORKOUT_FILE_PREFIX)) return emptyList()
    val session = decodeWorkoutSession(text)
    return if (session.finishedAt == null) emptyList() else listOf(session.entry())
}
