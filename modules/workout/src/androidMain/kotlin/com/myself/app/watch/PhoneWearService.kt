package com.myself.app.watch

import android.net.Uri
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.myself.app.health.healthGateway
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.filesPath
import com.myself.app.workout.WorkoutStore
import com.myself.app.workout.WorkoutServer
import com.myself.app.ui.AppEvents
import com.myself.app.wearlink.WearJson
import com.myself.app.wearlink.WearPaths
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate

/**
 * The phone's side of the watch link. Google Play services starts it when the watch sends
 * something, also with the app closed:
 *
 * - a finished workout (`/myself/workout/session/…`): saved like one done on the phone, the item
 *   deleted (the watch reads that as "arrived"), the plan sent back (the suggestion moves on, the
 *   loads are the new ones), then the upload to the server. If the server is out of reach the
 *   6-hour sync sends it later, as for a workout done on the phone.
 * - "send me the plan" ([WearPaths.REQUEST]): the plan, fresh.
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
        runBlocking {
            var saved = 0
            arrived.forEach { (uri, bytes) -> if (receive(uri, bytes)) saved += 1 }
            runCatching { WatchPublisher.publish(applicationContext) }
            if (saved > 0) {
                runCatching { ReminderScheduler.reschedule(applicationContext) }
                withTimeoutOrNull(UPLOAD_TIMEOUT_MS) { runCatching { WorkoutServer.syncNow(applicationContext) } }
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearPaths.REQUEST && event.path != WearPaths.Legacy.REQUEST) return
        runBlocking { runCatching { WatchPublisher.publish(applicationContext) } }
    }

    /** Saves one workout from the watch and deletes its item. True when it was written. */
    private suspend fun receive(uri: Uri, bytes: ByteArray?): Boolean {
        val result = bytes?.let { runCatching { WearJson.decodeSession(it.decodeToString()) }.getOrNull() }
        var saved = false
        if (result != null) {
            val store = WorkoutStore(applicationContext.filesPath)
            val session = sessionFromWatch(result, store.find(result.date, result.day), store.peekActive())
            if (session != null) {
                // Last night's sleep, as the phone records it when a workout is finished there.
                val sleep = session.sleepHours ?: runCatching {
                    healthGateway(applicationContext).readNightSleepHours(LocalDate.parse(result.date))
                }.getOrNull()
                store.save(session.copy(sleepHours = sleep))
                AppEvents.workoutFromWatch.tryEmit(result.date to result.day)
                saved = true
            }
        }
        // Delete it even when it could not be read or was older: otherwise the watch waits forever.
        runCatching { Wearable.getDataClient(applicationContext).deleteDataItems(uri).await() }
        return saved
    }

    private companion object {
        const val UPLOAD_TIMEOUT_MS = 60_000L
    }
}
