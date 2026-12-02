package com.myself.wear

import com.myself.app.wearlink.WearSession
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Lisbon dates and times, written the way the phone writes them (`2026-11-25T18:00:00+00:00`). */
object Lisbon {
    private val zone: ZoneId = ZoneId.of("Europe/Lisbon")
    private val iso: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx")
    private val clock: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun today(now: Long): String = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toString()

    fun format(now: Long): String = Instant.ofEpochMilli(now).atZone(zone).truncatedTo(ChronoUnit.SECONDS).format(iso)

    /** "14:32" (Lisbon) for an ISO time, or null. */
    fun clock(isoTime: String): String? =
        runCatching { OffsetDateTime.parse(isoTime).atZoneSameInstant(zone).format(clock) }.getOrNull()

    /** "14:32" (Lisbon) for a wall-clock time. */
    fun clock(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(clock)

    /** "14:32:05" (Lisbon): the end of a rest, read on a dimmed screen that shows no seconds. */
    fun clockSeconds(millis: Long): String = Instant.ofEpochMilli(millis).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm:ss"))

    /** Whole minutes between two ISO times, at least 1. */
    fun minutes(start: String, end: String): Int? = runCatching {
        val from = OffsetDateTime.parse(start)
        val to = OffsetDateTime.parse(end)
        ChronoUnit.MINUTES.between(from, to).toInt().coerceAtLeast(1)
    }.getOrNull()
}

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
