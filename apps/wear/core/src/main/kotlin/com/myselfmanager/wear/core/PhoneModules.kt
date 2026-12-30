package com.myselfmanager.wear.core

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.myselfmanager.app.wearlink.WearJson
import com.myselfmanager.app.wearlink.WearModules
import com.myselfmanager.app.wearlink.WearPaths
import com.myselfmanager.app.wearlink.WearShellPaths
import com.myselfmanager.wear.core.ui.WatchAccent
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

/**
 * Which modules are on on the phone ([WearShellPaths.MODULES]), through the Wearable Data Layer.
 * The Data Layer keeps the phone's last word on the watch, so it is there with the phone away.
 * Every call fails quietly.
 */
class PhoneModules(context: Context) {
    private val app = context.applicationContext
    private val data get() = Wearable.getDataClient(app)

    /** The phone's last word, as kept on the watch; null before the first one. */
    suspend fun cached(): WearModules? = runCatching {
        val buffer = data.getDataItems(Uri.Builder().scheme(PutDataRequest.WEAR_URI_SCHEME).path(WearShellPaths.MODULES).build()).await()
        try {
            buffer.firstNotNullOfOrNull { item -> item.data?.let(::decode) }
        } finally {
            buffer.release()
        }
    }.getOrNull()

    /** Each new word from the phone, while collected. */
    fun changes(): Flow<WearModules> = callbackFlow {
        val listener = DataClient.OnDataChangedListener { events ->
            events.forEach { event ->
                if (event.type == DataEvent.TYPE_CHANGED && event.dataItem.uri.path == WearShellPaths.MODULES) {
                    event.dataItem.data?.let(::decode)?.let { trySend(it) }
                }
            }
        }
        data.addListener(listener)
        awaitClose { data.removeListener(listener) }
    }

    /** Asks the phone app to say again; the answer comes through [changes]. */
    suspend fun request() {
        runCatching {
            Wearable.getCapabilityClient(app)
                .getCapability(WearPaths.PHONE_CAPABILITY, CapabilityClient.FILTER_REACHABLE)
                .await()
                .nodes
                .forEach { node -> Wearable.getMessageClient(app).sendMessage(node.id, WearShellPaths.MODULES_REQUEST, ByteArray(0)).await() }
        }
    }

    private fun decode(bytes: ByteArray): WearModules? = runCatching { WearJson.decodeModules(bytes.decodeToString()) }.getOrNull()
}

/** The skeleton's state: which modules are on on the phone (null until it says), and its accent. */
class ShellViewModel(app: Application) : AndroidViewModel(app) {
    private val phone = PhoneModules(app)
    private val _on = MutableStateFlow<List<String>?>(null)

    /** The ids of the modules on on the phone, in its order; null until the phone says. */
    val on: StateFlow<List<String>?> = _on.asStateFlow()

    init {
        viewModelScope.launch {
            phone.changes().collect {
                _on.value = it.on
                WatchAccent.follow(app, it.accent)
            }
        }
        viewModelScope.launch {
            phone.cached()?.let { cached ->
                if (_on.value == null) {
                    _on.value = cached.on
                    WatchAccent.follow(app, cached.accent)
                }
            }
            phone.request()
        }
    }
}
