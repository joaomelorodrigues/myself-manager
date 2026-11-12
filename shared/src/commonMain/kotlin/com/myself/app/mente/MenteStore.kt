package com.myself.app.mente

import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.myself.app.export.LisbonTime
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import com.myself.app.settings.SettingsRepository
import okio.Path

@Serializable
data class MenteAttempt(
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
data class MenteFile(
    val attempts: List<MenteAttempt> = emptyList(),
    val places: List<String> = emptyList(),
    val cards: List<RecallCard> = emptyList(),
    val notes: List<PrivateNote> = emptyList(),
    val intentions: List<Intention> = emptyList(),
    /** Best result per game in Mente → Jogos, by game id. Each finished game is also an attempt. */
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

class MenteStore(root: Path) {
    private val folder = root / "mente"
    private val file = folder / "history.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun read(): MenteFile = synchronized(lock) {
        if (!file.isFile) return MenteFile()
        runCatching { json.decodeFromString<MenteFile>(file.readText()) }.getOrDefault(MenteFile())
    }

    fun write(data: MenteFile): Unit = synchronized(lock) {
        folder.mkdirs()
        val text = json.encodeToString(data)
        val tmp = folder / "history.json.tmp"
        tmp.writeText(text)
        if (!tmp.renameTo(file)) file.writeText(text)
    }

    fun attempts(exercise: String): List<MenteAttempt> = read().attempts.filter { it.exercise == exercise }
}

private const val MENTE_FOLDER = "/MyHealth/Mente"

@Serializable
private data class MenteDayUpload(val date: String, val attempts: List<MenteAttempt>)

fun menteDayPayload(data: MenteFile, day: LocalDate): String {
    val today = data.attempts.filter { attemptDay(it.at) == day.toString() }
    return Json.encodeToString(MenteDayUpload(day.toString(), today))
}

suspend fun uploadMenteDay(context: PlatformContext, data: MenteFile) {
    val settings = SettingsRepository(context).get()
    if (!settings.isComplete) return
    val day = LisbonTime.today()
    val body = menteDayPayload(data, day)
    val base = normalizeNasBaseUrl(settings.baseUrl)
    val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
    val session = client.openSession(settings.username, settings.password, settings.menteFolder(), settings.deviceId, deviceName = settings.deviceName)
    try {
        session.upload(com.myself.app.nas.NamedBytes("mente_${day}.json", body.encodeToByteArray()))
    } finally {
        runCatching { session.close() }
    }
}

fun dueCards(cards: List<RecallCard>, today: LocalDate): List<RecallCard> =
    cards.filter { runCatching { LocalDate.parse(it.due) <= today }.getOrDefault(true) }

val RECALL_GAPS = listOf(1, 3, 7, 14)
