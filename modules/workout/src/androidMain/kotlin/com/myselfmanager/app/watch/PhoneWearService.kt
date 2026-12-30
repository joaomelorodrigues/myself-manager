package com.myselfmanager.app.watch

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.myselfmanager.app.health.healthGateway
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.workout.WorkoutStore
import com.myselfmanager.app.workout.WorkoutServer
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.wearlink.WearJson
import com.myselfmanager.app.wearlink.WearPaths
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate

/**
 * The phone's side of the watch link. Google Play services starts it when the watch sends
 * something, also with the app closed:
 *
 * - a finished workout (`/myself-manager/workout/session/…`): saved like one done on the phone, the item
 *   deleted (the watch reads that as "arrived"), the plan sent back (the suggestion moves on, the
 *   loads are the new ones), then the upload to the server. If the server is out of reach the
 *   6-hour sync sends it later, as for a workout done on the phone.
 * - "send me the plan" ([WearPaths.REQUEST]): the plan, fresh, and any workout still waiting.
 *
 * A workout this app can't read (from a newer watch app) or save stays where it is, for a later try.
 *
 * Workouts and requests at the paths of an older watch app ([WearPaths.Legacy]) are taken the same way.
 *
 * The callbacks run on a background thread, so the work is done right there.
 */
class PhoneWearService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        // The buffer is closed when this returns: copy what is needed first.
        val arrived = events
            .filter { it.type == DataEvent.TYPE_CHANGED && WearPaths.sessionKey(it.dataItem.uri.path.orEmpty()) != null }
            .map { it.dataItem.uri to it.dataItem.data?.copyOf() }
        if (arrived.isEmpty()) return
        runBlocking { take(arrived) }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearPaths.REQUEST && event.path != WearPaths.Legacy.REQUEST) return
        runBlocking { take(runCatching { waiting() }.getOrDefault(emptyList())) }
    }

    /** The workouts still in the Data Layer: those an earlier try could not read or save. */
    private suspend fun waiting(): List<Pair<Uri, ByteArray?>> {
        val items = Wearable.getDataClient(applicationContext).dataItems.await()
        return try {
            items.filter { WearPaths.sessionKey(it.uri.path.orEmpty()) != null }.map { it.uri to it.data?.copyOf() }
        } finally {
            items.release()
        }
    }

    /** Takes [workouts], sends the plan back and, when one was saved, uploads it. */
    private suspend fun take(workouts: List<Pair<Uri, ByteArray?>>) {
        val data = Wearable.getDataClient(applicationContext)
        val saved = workouts.count { (uri, bytes) ->
            runCatching { receiveWorkout(applicationContext, bytes) { data.deleteDataItems(uri).await() } }.getOrDefault(false)
        }
        runCatching { WatchPublisher.publish(applicationContext) }
        if (saved > 0) {
            runCatching { ReminderScheduler.reschedule(applicationContext) }
            withTimeoutOrNull(UPLOAD_TIMEOUT_MS) { runCatching { WorkoutServer.syncNow(applicationContext) } }
        }
    }

    private companion object {
        const val UPLOAD_TIMEOUT_MS = 60_000L
    }
}

/**
 * Saves one workout from the watch, then deletes its item ([delete]). True when it was written.
 * One that can't be read stays in the Data Layer.
 */
internal suspend fun receiveWorkout(context: Context, bytes: ByteArray?, delete: suspend () -> Unit): Boolean {
    val result = bytes?.let { runCatching { WearJson.decodeSession(it.decodeToString()) }.getOrNull() } ?: return false
    val store = WorkoutStore(context.filesPath)
    val session = sessionFromWatch(result, store.find(result.date, result.day), store.peekActive())
    if (session != null) {
        // Last night's sleep, as the phone records it when a workout is finished there.
        val sleep = session.sleepHours ?: runCatching { healthGateway(context).readNightSleepHours(LocalDate.parse(result.date)) }.getOrNull()
        store.save(session.copy(sleepHours = sleep))
        AppEvents.workoutFromWatch.tryEmit(result.date to result.day)
    }
    // Also when the phone's own was newer: the watch reads the item gone as "arrived".
    runCatching { delete() }
    return session != null
}
