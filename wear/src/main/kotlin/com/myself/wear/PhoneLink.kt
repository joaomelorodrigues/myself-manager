package com.myself.wear

import android.content.Context
import android.net.Uri
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.myself.app.wearlink.WearJson
import com.myself.app.wearlink.WearPaths
import com.myself.app.wearlink.WearPlan
import com.myself.app.wearlink.WearSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/** Something the phone did: published a plan, or took a workout (deleted its item). */
sealed interface PhoneEvent {
    data class Plan(val plan: WearPlan) : PhoneEvent
    data class Arrived(val date: String, val day: String) : PhoneEvent
    /** New exercise animations ([WearPaths.GIFS]); the item is frozen, safe to keep. */
    data class Gifs(val item: DataItem) : PhoneEvent
}

/**
 * The watch's side of the Wearable Data Layer (see `WearPaths`). Every call fails quietly: with
 * the phone away the watch keeps training from its copy and the workouts wait in the Data Layer.
 */
class PhoneLink(context: Context) {
    private val app = context.applicationContext
    private val data get() = Wearable.getDataClient(app)

    /** The last plan the phone published, as kept on the watch; null before the first one. */
    suspend fun cachedPlan(): WearPlan? = runCatching {
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WearPaths.PLAN).build()
        val buffer = data.getDataItems(uri).await()
        try {
            buffer.mapNotNull { item -> item.data?.let { decodePlan(it) } }.maxByOrNull { it.generatedAt }
        } finally {
            buffer.release()
        }
    }.getOrNull()

    /** New plans, and workouts the phone took, while collected. */
    fun events(): Flow<PhoneEvent> = callbackFlow {
        val listener = DataClient.OnDataChangedListener { events ->
            events.forEach { event ->
                val path = event.dataItem.uri.path.orEmpty()
                when {
                    path == WearPaths.PLAN && event.type == DataEvent.TYPE_CHANGED ->
                        event.dataItem.data?.let { decodePlan(it) }?.let { trySend(PhoneEvent.Plan(it)) }
                    path == WearPaths.GIFS && event.type == DataEvent.TYPE_CHANGED ->
                        trySend(PhoneEvent.Gifs(event.dataItem.freeze()))
                    path.startsWith(WearPaths.SESSION_PREFIX) && event.type == DataEvent.TYPE_DELETED ->
                        sessionKey(path)?.let { (date, day) -> trySend(PhoneEvent.Arrived(date, day)) }
                }
            }
        }
        data.addListener(listener)
        awaitClose { data.removeListener(listener) }
    }

    /** Asks the phone app for a fresh plan. False when no phone with the app is in reach. */
    suspend fun requestPlan(): Boolean = runCatching {
        val phones = Wearable.getCapabilityClient(app)
            .getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
            .await()
            .nodes
        phones.forEach { node -> Wearable.getMessageClient(app).sendMessage(node.id, WearPaths.REQUEST, ByteArray(0)).await() }
        phones.isNotEmpty()
    }.getOrDefault(false)

    /** Hands a finished workout to the Data Layer, which delivers it when the phone is in reach. */
    suspend fun send(session: WearSession): Boolean = runCatching {
        val request = PutDataRequest.create(WearPaths.session(session.date, session.day))
            .setData(WearJson.encodeSession(session).encodeToByteArray())
            .setUrgent()
        data.putDataItem(request).await()
        true
    }.getOrDefault(false)

    /** The workouts still waiting for the phone (their items are still here), or null if unknown. */
    suspend fun waiting(): Set<Pair<String, String>>? = runCatching {
        val local = Wearable.getNodeClient(app).localNode.await().id
        val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).authority(local).path(WearPaths.SESSION_PREFIX).build()
        val buffer = data.getDataItems(uri, DataClient.FILTER_PREFIX).await()
        try {
            buffer.mapNotNull { sessionKey(it.uri.path.orEmpty()) }.toSet()
        } finally {
            buffer.release()
        }
    }.getOrNull()

    /**
     * Copies the animations the phone published that are not on the watch yet: from [item], or
     * from the copy the Data Layer keeps when null (at start).
     */
    suspend fun syncGifs(item: DataItem? = null) {
        val items = item?.let { listOf(it) } ?: runCatching {
            val uri = Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WearPaths.GIFS).build()
            val buffer = data.getDataItems(uri).await()
            try {
                buffer.map { it.freeze() }
            } finally {
                buffer.release()
            }
        }.getOrDefault(emptyList())
        items.forEach { dataItem ->
            val map = runCatching { DataMapItem.fromDataItem(dataItem).dataMap }.getOrNull() ?: return@forEach
            map.keySet().filterNot { WatchGifs.has(it) }.forEach { name ->
                runCatching {
                    val asset = map.getAsset(name) ?: return@runCatching
                    val response = data.getFdForAsset(asset).await()
                    val bytes = try {
                        withContext(Dispatchers.IO) { response.inputStream.use { it.readBytes() } }
                    } finally {
                        response.release()
                    }
                    WatchGifs.save(name, bytes)
                }
            }
        }
    }

    private fun decodePlan(bytes: ByteArray): WearPlan? = runCatching { WearJson.decodePlan(bytes.decodeToString()) }.getOrNull()

    private companion object {
        /** `/myself/treino/sessao/2026-11-25_U1` → (2026-11-25, U1). */
        fun sessionKey(path: String): Pair<String, String>? {
            val key = path.removePrefix(WearPaths.SESSION_PREFIX).takeIf { it != path } ?: return null
            val date = key.substringBefore('_', "")
            val day = key.substringAfter('_', "")
            return if (date.isEmpty() || day.isEmpty()) null else date to day
        }
    }
}
