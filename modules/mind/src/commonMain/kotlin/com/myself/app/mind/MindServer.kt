package com.myself.app.mind

import com.myself.app.migration.MIND_OLD_FOLDER
import com.myself.app.migration.MIND_OLD_PREFIX
import com.myself.app.migration.NasToServer
import com.myself.app.migration.inEnglish
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.server.RecordServer
import com.myself.app.sharelink.Entry
import com.myself.app.sharelink.EntryChange
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement

/** Mind's folder on the NAS, below the base folder, from before the Myself Server: one `mind_<day>.json` per day, kept as an archive. */
const val MIND_FOLDER = "Mind"

/** Mind's entries on the Myself Server: a day's exercises each. */
const val ENTRY_DAY = "day"

/**
 * Mind on the Myself Server: each day's exercises (scores only: notes, intentions and recall
 * cards stay on the phone) go up to the person's own space as they are done, and come back to a
 * phone that has none. Its days on the NAS are taken there once ([NasToServer]).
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
    before = { context, queue ->
        NasToServer.moveRecords(context, MindModule, listOf(MIND_FOLDER, MIND_OLD_FOLDER), queue) { _, name, text -> nasDay(name, text) }
    },
)

/** [day]'s exercises in [data], to go up; nothing for a day without any. */
suspend fun recordMindDay(context: PlatformContext, data: MindFile, day: LocalDate) {
    val entry = mindDayEntry(MindDay(day.toString(), data.attempts.filter { attemptDay(it.at) == day.toString() }))
    if (entry != null) MindServer.record(context, listOf(entry))
}

/** A day's exercises, as Mind keeps them on the server (and kept them on the NAS). */
@Serializable
internal data class MindDay(val date: String, val attempts: List<MindAttempt>)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** The day's text as it went to the NAS, scores only. */
fun mindDayPayload(data: MindFile, day: LocalDate): String =
    json.encodeToString(MindDay.serializer(), MindDay(day.toString(), data.attempts.filter { attemptDay(it.at) == day.toString() }))

private fun mindDayEntry(day: MindDay): EntryChange? =
    if (day.attempts.isEmpty() || runCatching { LocalDate.parse(day.date) }.isFailure) null
    else EntryChange(ENTRY_DAY, day.date, json.encodeToJsonElement(day))

/** A day's file on the NAS (`mind_<day>.json`, or by its old name), as its entry; none for another file. */
internal fun nasDay(name: String, text: String): List<EntryChange> {
    if (!name.startsWith("mind_") && !name.startsWith(MIND_OLD_PREFIX)) return emptyList()
    val day = json.decodeFromString<MindDay>(text)
    return listOfNotNull(mindDayEntry(day.copy(attempts = MindFile(attempts = day.attempts).inEnglish().attempts)))
}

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
