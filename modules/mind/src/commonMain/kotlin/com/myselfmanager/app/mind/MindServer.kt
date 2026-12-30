package com.myselfmanager.app.mind

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.server.RecordServer
import com.myselfmanager.app.sharelink.Entry
import com.myselfmanager.app.sharelink.EntryChange
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** Mind's entries on the Myself Manager Server: a day's exercises each. */
const val ENTRY_DAY = "day"

/**
 * Mind on the Myself Manager Server: each day's exercises (scores only: notes, intentions and recall
 * cards stay on the phone) go up to the person's own space as they are done, and a phone gets back
 * those it lacks.
 */
val MindServer = RecordServer(
    module = { MindModule },
    collections = setOf(ENTRY_DAY),
    all = { context -> MindStore(context.filesPath).read().dayEntries() },
    isEmpty = { context -> MindStore(context.filesPath).read().attempts.isEmpty() },
    restore = { context, entries ->
        val store = MindStore(context.filesPath)
        val before = store.read().attempts.size
        store.update { it.withDays(entries) }.attempts.size - before
    },
)

/** [day]'s exercises in [data], to go up; nothing for a day without any. */
suspend fun recordMindDay(context: PlatformContext, data: MindFile, day: LocalDate) {
    val entry = data.dayEntry(day)
    if (entry != null) MindServer.record(context, listOf(entry))
}

/** A day's exercises, as Mind keeps them on the server. */
@Serializable
internal data class MindDay(val date: String, val attempts: List<MindAttempt>)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** [day]'s exercises as its entry, scores only; none for a day without any. */
internal fun MindFile.dayEntry(day: LocalDate): EntryChange? =
    mindDayEntry(MindDay(day.toString(), attempts.filter { attemptDay(it.at) == day.toString() }))

private fun mindDayEntry(day: MindDay): EntryChange? =
    if (day.attempts.isEmpty() || isoDateOrNull(day.date) == null) null
    else EntryChange(ENTRY_DAY, day.date, json.encodeToJsonElement(day))

/** Every day with exercises, as entries. */
internal fun MindFile.dayEntries(): List<EntryChange> =
    attempts.groupBy { attemptDay(it.at) }.mapNotNull { (day, attempts) -> mindDayEntry(MindDay(day, attempts)) }

/** The days brought back from the server, with the exercises already here (the same one once). */
internal fun MindFile.withDays(entries: List<Entry>): MindFile {
    val days = entries.mapNotNull { entry -> entry.data?.let { runCatching { json.decodeFromJsonElement<MindDay>(it) }.getOrNull() } }
    if (days.isEmpty()) return this
    val all = (attempts + days.flatMap { it.attempts }).distinctBy { it.exercise to it.at }.sortedBy { it.at }
    return copy(attempts = all)
}
