package com.myselfmanager.app.workout

import com.myselfmanager.app.migration.inEnglish
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.RecordQueue
import com.myselfmanager.app.server.RecordServer
import com.myselfmanager.app.server.forgetSpace
import com.myselfmanager.app.server.knownPersonalSpace
import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import com.myselfmanager.app.watch.WatchLink
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** Workout's entries on the Myself Manager Server: a finished session each, `<date>_<day>`. */
const val ENTRY_SESSION = "session"

/**
 * Workout on the Myself Manager Server: each finished session (on the phone or on the watch) goes up to
 * the person's own space, and a phone gets back those it lacks, including one an assistant logged.
 * Your plan is there too, the same on every phone ([WorkoutPlanEntries]).
 * A sync also refreshes the watch's copy of the plan, which follows the calendar (week, suggestion)
 * even with the app closed.
 */
val WorkoutServer = RecordServer(
    module = { WorkoutModule },
    collections = setOf(ENTRY_SESSION),
    all = { context -> WorkoutStore(context.filesPath).list().filter { it.finishedAt != null }.map { it.entry() } },
    isEmpty = { context -> WorkoutStore(context.filesPath).list().none { it.finishedAt != null } },
    restore = { context, entries ->
        val store = WorkoutStore(context.filesPath)
        // One on the phone stays as it is: it may be under way.
        val here = store.list().map { it.fileName() }.toSet()
        entries.sessions().filter { it.fileName() !in here }.onEach(store::save).size
    },
    document = { context ->
        // A plan file that can't be read isn't a plan emptied: the server's copy is taken as on a new phone.
        if (!CustomPlanStore(context.filesPath).readable()) context.knownPersonalSpace(WorkoutModule)?.let { context.forgetSpace(WorkoutModule, it) }
        WorkoutPlanEntries(context)
    },
    alwaysRestore = true,
    before = { context, queue ->
        WatchLink.planChanged(context)
        queuePending(context, queue)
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
