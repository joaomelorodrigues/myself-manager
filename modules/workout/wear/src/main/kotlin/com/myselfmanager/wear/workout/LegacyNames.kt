package com.myselfmanager.wear.workout

import java.io.File

/*
 * What the watch app saved in Portuguese until December 2026, and the English names it uses now.
 * Only this file knows the old names. Once no watch has them any more, it and its callers can go.
 */
internal object LegacyNames {
    /** Old file name → new file name, in the watch's files folder. */
    private val FILES = mapOf(
        "treino-atual.json" to WatchStore.CURRENT_FILE,
        "treinos-feitos.json" to WatchStore.FINISHED_FILE,
    )

    /** Old [Finished.status] values → new ones. */
    private val STATUSES = mapOf(
        "fila" to Finished.QUEUED,
        "chegou" to Finished.ARRIVED,
        "por-enviar" to Finished.NOT_SENT,
    )

    /** The notification channel of a workout in progress, before it had an English id. */
    const val WORKOUT_CHANNEL = "treino"

    /** Moves the files in [dir] to their new names; a file already under the new name stays. */
    fun migrateFiles(dir: File) {
        FILES.forEach { (old, new) ->
            val from = File(dir, old)
            val to = File(dir, new)
            if (from.isFile && !to.exists()) from.renameTo(to)
        }
    }

    fun status(value: String): String = STATUSES[value] ?: value
}
