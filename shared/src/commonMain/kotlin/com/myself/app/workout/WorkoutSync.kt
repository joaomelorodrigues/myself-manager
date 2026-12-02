package com.myself.app.workout

import com.myself.app.migration.NasFolderMigration
import com.myself.app.migration.legacyNasFiles
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository

suspend fun uploadPendingWorkouts(context: PlatformContext): Int {
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return 0
    val store = WorkoutStore(context.filesPath)
    val pending = store.pending()
    if (pending.isEmpty()) return 0
    NasFolderMigration.ensure(context, settings)
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(
        username = settings.username,
        password = settings.password,
        destinationFolder = settings.workoutFolder(),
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

/**
 * Pulls the workouts on the NAS when this phone has no local sessions yet: `workout_*.json`, and
 * any still under an older name or in the older folder (read first, so the newer copy wins).
 */
suspend fun restoreWorkouts(context: PlatformContext): Int {
    val store = WorkoutStore(context.filesPath)
    if (store.list().isNotEmpty()) return 0
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return 0
    NasFolderMigration.ensure(context, settings)
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(
        username = settings.username,
        password = settings.password,
        destinationFolder = settings.baseFolderPath(),
        deviceId = settings.deviceId,
        deviceName = settings.deviceName,
    )
    val restored = mutableSetOf<String>()
    try {
        val folder = NasSettings.WORKOUT_FOLDER
        val current = session.listNames(folder)
            .filter { it.startsWith(WORKOUT_FILE_PREFIX) && it.endsWith(".json") }
            .map { "$folder/$it" }
        val paths = legacyNasFiles(session, folder).filter { it.endsWith(".json") } + current
        for (path in paths) {
            val parsed = decodeWorkoutSession(session.download(path)).copy(uploaded = true)
            store.save(parsed)
            restored += parsed.fileName()
        }
    } finally {
        session.close()
    }
    return restored.size
}
