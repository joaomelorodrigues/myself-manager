package com.myself.app.mind

import com.myself.app.migration.inEnglish
import com.myself.app.migration.migrateLegacyFiles
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import okio.Path

@Serializable
data class MindAttempt(
    val exercise: String,
    val at: String,
    val score: Double,
    val detail: String,
    val level: Int,
)

@Serializable
data class RecallCard(
    val id: String,
    val prompt: String,
    val answer: String,
    val intervalIndex: Int = 0,
    val due: String,
)

@Serializable
data class MindFile(
    val attempts: List<MindAttempt> = emptyList(),
    val places: List<String> = emptyList(),
    val cards: List<RecallCard> = emptyList(),
    val notes: List<PrivateNote> = emptyList(),
    val intentions: List<Intention> = emptyList(),
    /** Best result per game in Mind → Games, by game id. Each finished game is also an attempt. */
    val games: Map<String, GameBest> = emptyMap(),
)

@Serializable
data class PrivateNote(
    val id: String,
    val kind: String,
    val at: String,
    val body: String,
    val before: Int = 0,
    val after: Int = 0,
)

@Serializable
data class Intention(
    val id: String,
    val text: String,
    val day: String,
    val done: Boolean? = null,
)

class MindStore(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val folder = root / "mind"
    private val file = folder / "history.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun read(): MindFile = synchronized(lock) {
        if (!file.isFile) return MindFile()
        runCatching { json.decodeFromString<MindFile>(file.readText()).inEnglish() }.getOrDefault(MindFile())
    }

    fun write(data: MindFile): Unit = synchronized(lock) {
        folder.mkdirs()
        val text = json.encodeToString(data)
        val tmp = folder / "history.json.tmp"
        tmp.writeText(text)
        if (!tmp.renameTo(file)) file.writeText(text)
    }

    /** [change] made to the file as it is now, with nothing else writing it meanwhile (a restore, the page). */
    fun update(change: (MindFile) -> MindFile): MindFile = synchronized(lock) {
        val before = read()
        val after = change(before)
        if (after != before) write(after)
        after
    }

    fun attempts(exercise: String): List<MindAttempt> = read().attempts.filter { it.exercise == exercise }

    private companion object {
        // One for every store: the page's and a sync's are different objects on the same file.
        val lock = SynchronizedObject()
    }
}

fun dueCards(cards: List<RecallCard>, today: LocalDate): List<RecallCard> =
    cards.filter { runCatching { LocalDate.parse(it.due) <= today }.getOrDefault(true) }

val RECALL_GAPS = listOf(1, 3, 7, 14)
