package com.myselfmanager.app.modules

import android.content.Context
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.settings.AccentChoice
import com.myselfmanager.app.wearlink.WearJson
import com.myselfmanager.app.wearlink.WearModules
import com.myselfmanager.app.wearlink.WearShellPaths
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await

/**
 * One data item at [WearShellPaths.MODULES]: the Data Layer keeps it while the watch is away and
 * hands it over when they meet. The same list and accent again change nothing on the watch. A phone without
 * the Wearable API (no Google Play services) throws, and that is ignored.
 */
actual object WatchModulesLink {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    actual fun publish(context: PlatformContext, on: List<String>, accent: String) {
        val app = context.applicationContext
        scope.launch { runCatching { put(app, on, accent) } }
    }

    internal suspend fun put(context: Context, on: List<String>, accent: String) {
        val request = PutDataRequest.create(WearShellPaths.MODULES)
            .setData(WearJson.encodeModules(WearModules(on, accent)).encodeToByteArray())
            .setUrgent()
        Wearable.getDataClient(context).putDataItem(request).await()
    }
}

/**
 * The watch app asking which modules are on ([WearShellPaths.MODULES_REQUEST]). Google Play
 * services starts it, also with the app closed; the callback runs on a background thread.
 */
class WatchModulesService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != WearShellPaths.MODULES_REQUEST) return
        val accent = AccentChoice.read(applicationContext).id
        runBlocking { runCatching { WatchModulesLink.put(applicationContext, applicationContext.modulesOn().map { it.id }, accent) } }
    }
}
