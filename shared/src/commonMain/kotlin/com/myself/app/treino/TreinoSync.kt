package com.myself.app.treino

import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.settings.SettingsRepository

suspend fun uploadPendingTreinos(context: PlatformContext): Int {
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return 0
    val store = TreinoStore(context.filesPath)
    val pending = store.pending()
    if (pending.isEmpty()) return 0
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(
        username = settings.username,
        password = settings.password,
        destinationFolder = settings.treinoFolder(),
        deviceId = settings.deviceId,
        deviceName = settings.deviceName,
    )
    var sent = 0
    try {
        for (item in pending) {
            val result = session.upload(NamedBytes(item.fileName(), item.encode().encodeToByteArray()))
            if (result.success) {
                store.save(item.copy(uploaded = true))
                sent += 1
            }
        }
    } finally {
        session.close()
        session.deviceId?.let { SettingsRepository(context).updateSession(it, otpNeeded = false) }
    }
    return sent
}

/** Pulls treino_*.json when this phone has no local sessions yet. */
suspend fun restoreTreinos(context: PlatformContext): Int {
    val store = TreinoStore(context.filesPath)
    if (store.list().isNotEmpty()) return 0
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return 0
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(
        username = settings.username,
        password = settings.password,
        destinationFolder = settings.treinoFolder(),
        deviceId = settings.deviceId,
        deviceName = settings.deviceName,
    )
    var restored = 0
    try {
        val names = session.listNames().filter { it.startsWith("treino_") && it.endsWith(".json") }
        for (name in names) {
            val parsed = decodeTreinoSession(session.download(name)).copy(uploaded = true)
            store.save(parsed)
            restored += 1
        }
    } finally {
        session.close()
    }
    return restored
}
