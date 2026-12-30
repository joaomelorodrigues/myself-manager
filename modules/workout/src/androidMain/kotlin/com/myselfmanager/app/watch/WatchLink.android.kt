package com.myselfmanager.app.watch

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.readBytes
import com.myselfmanager.app.wearlink.WearJson
import com.myselfmanager.app.wearlink.WearPaths
import com.myselfmanager.app.wearlink.WearPlan
import com.myselfmanager.app.workout.ExerciseGifs
import com.myselfmanager.app.workout.GifCache
import com.myselfmanager.app.workout.GifSource
import com.myselfmanager.app.workout.GifState
import com.myselfmanager.app.workout.WorkoutFiles
import com.myselfmanager.app.workout.WorkoutStore
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

actual object WatchLink {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    actual fun planChanged(context: PlatformContext) {
        val app = context.applicationContext
        scope.launch { runCatching { WatchPublisher.publish(app) } }
    }
}

/**
 * Puts the plan where the watch reads it: one data item at [WearPaths.PLAN], then the plan's
 * exercise animations as assets of [WearPaths.GIFS]. The Data Layer keeps both while the watch is
 * away and hands them over when they meet; an animation already on the watch is not sent again.
 * A phone without the Wearable API (no Google Play services) throws here, and the callers ignore it.
 */
internal object WatchPublisher {
    private val lock = Mutex()
    private const val GIF_WAIT_MS = 30_000L

    suspend fun publish(context: Context) = lock.withLock {
        val store = WorkoutStore(context.filesPath)
        val now = Clock.System.now()
        val plan = wearPlanFor(store.peekActive(), store.list(), LisbonTime.today(now), LisbonTime.format(now))
        val data = Wearable.getDataClient(context)
        val request = PutDataRequest.create(WearPaths.PLAN)
            .setData(WearJson.encodePlan(plan).encodeToByteArray())
            .setUrgent()
        data.putDataItem(request).await()
        publishGifs(context, plan)
        // What an older version published at the old paths; the watch reads the new ones.
        listOf(WearPaths.Legacy.PLAN, WearPaths.Legacy.GIFS).forEach { path ->
            runCatching { data.deleteDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(path).build()).await() }
        }
    }

    /**
     * The animations of every exercise in [plan]: bundled ones from the app, the others from the
     * phone's download cache, downloaded now if they are not there yet. One that cannot be had (no
     * internet) is left out this time and goes with a later copy of the plan.
     */
    private suspend fun publishGifs(context: Context, plan: WearPlan) {
        val names = plan.days.flatMap { it.exercises }.mapNotNull { it.gif }.distinct()
        if (names.isEmpty()) return
        val cache = ExerciseGifs.cache(context)
        val found = withTimeoutOrNull(GIF_WAIT_MS) {
            coroutineScope {
                names.map { name -> async { name to runCatching { gifBytes(cache, name) }.getOrNull() } }.awaitAll()
            }
        }.orEmpty()
        val request = PutDataMapRequest.create(WearPaths.GIFS)
        found.forEach { (name, bytes) -> if (bytes != null) request.dataMap.putAsset(name, Asset.createFromBytes(bytes)) }
        if (request.dataMap.isEmpty) return
        Wearable.getDataClient(context).putDataItem(request.asPutDataRequest()).await()
    }

    private suspend fun gifBytes(cache: GifCache, name: String): ByteArray? = when (val source = cache.source(name)) {
        is GifSource.Bundled -> WorkoutFiles.readBytes(source.resourcePath)
        is GifSource.Cached -> source.path.readBytes()
        GifSource.Missing -> (cache.fetch(name) as? GifState.Ready)?.path?.readBytes()
    }
}
