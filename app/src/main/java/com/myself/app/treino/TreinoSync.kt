package com.myself.app.treino

import android.content.Context
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.settings.SettingsRepository

fun uploadPendingTreinos(context: Context): Int {
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return 0
    val store = TreinoStore(context.filesDir)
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
            val result = session.upload(NamedBytes(item.fileName(), item.encode().toByteArray(Charsets.UTF_8)))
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
fun restoreTreinos(context: Context): Int {
    val store = TreinoStore(context.filesDir)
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
