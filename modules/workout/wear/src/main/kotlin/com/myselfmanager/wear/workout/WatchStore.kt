package com.myselfmanager.wear.workout

import com.myselfmanager.app.wearlink.WearSession
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** A workout finished on this watch and where it is: on its way to the phone, or there. */
@Serializable
data class Finished(
    val session: WearSession,
    val label: String,
    /** [QUEUED] (handed to the Data Layer), [ARRIVED] (the phone took it) or [NOT_SENT] (to hand over again). */
    val status: String = QUEUED,
) {
    companion object {
        const val QUEUED = "queued"
        const val ARRIVED = "arrived"
        const val NOT_SENT = "not-sent"
    }
}

@Serializable
private data class FinishedFile(val items: List<Finished> = emptyList())

/**
 * The watch's own files: the workout in progress (so a restart picks it up where it was) and
 * the last workouts finished here.
 */
class WatchStore(private val dir: File) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val currentFile get() = File(dir, CURRENT_FILE)
    private val finishedFile get() = File(dir, FINISHED_FILE)
    private val lock = Any()

    init {
        LegacyNames.migrateFiles(dir)
    }

    fun current(): Workout? = synchronized(lock) {
        if (!currentFile.isFile) return null
        runCatching { json.decodeFromString(Workout.serializer(), currentFile.readText()) }.getOrNull()
    }

    fun saveCurrent(workout: Workout?) = synchronized(lock) {
        if (workout == null) {
            currentFile.delete()
        } else {
            write(currentFile, json.encodeToString(Workout.serializer(), workout))
        }
    }

    fun finished(): List<Finished> = synchronized(lock) {
        if (!finishedFile.isFile) return emptyList()
        runCatching { json.decodeFromString(FinishedFile.serializer(), finishedFile.readText()).items }
            .getOrDefault(emptyList())
            .map { it.copy(status = LegacyNames.status(it.status)) }
    }

    /** Adds or replaces (same day and workout) one finished workout; the newest 30 are kept. */
    fun saveFinished(item: Finished) = synchronized(lock) {
        val others = finished().filterNot { it.session.date == item.session.date && it.session.day == item.session.day }
        val items = (listOf(item) + others).sortedByDescending { it.session.finishedAt }.take(KEEP)
        write(finishedFile, json.encodeToString(FinishedFile.serializer(), FinishedFile(items)))
    }

    fun setStatus(date: String, day: String, status: String) {
        synchronized(lock) {
            val item = finished().firstOrNull { it.session.date == date && it.session.day == day } ?: return
            if (item.status != status) saveFinished(item.copy(status = status))
        }
    }

    private fun write(file: File, text: String) {
        dir.mkdirs()
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    companion object {
        const val CURRENT_FILE = "workout-current.json"
        const val FINISHED_FILE = "workouts-finished.json"
        private const val KEEP = 30
    }
}
