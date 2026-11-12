package com.myself.app.treino

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class ActivePlan(
    val planId: String = "corpo-12",
    val start: String = "2026-11-09",
)

/** One JSON file per session under filesDir/treinos. Works with no network. */
class TreinoStore(root: File) {
    private val dir = File(root, "treinos")
    private val activeFile = File(root, "treino-active.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun list(): List<TreinoSession> {
        val files = dir.listFiles { file -> file.isFile && file.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { decodeTreinoSession(file.readText(Charsets.UTF_8)) }.getOrNull()
        }.sortedByDescending { it.date + it.day }
    }

    @Synchronized
    fun find(date: String, day: String): TreinoSession? =
        list().firstOrNull { it.date == date && it.day == day }

    @Synchronized
    fun replaceAll(sessions: List<TreinoSession>) {
        dir.mkdirs()
        dir.listFiles()?.forEach { file -> if (file.isFile) file.delete() }
        sessions.forEach { save(it) }
    }

    @Synchronized
    fun save(session: TreinoSession) {
        dir.mkdirs()
        val file = File(dir, session.fileName())
        val text = session.encode()
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeText(text, Charsets.UTF_8)
        if (!tmp.renameTo(file)) {
            file.writeText(text, Charsets.UTF_8)
            tmp.delete()
        }
    }

    @Synchronized
    fun pending(): List<TreinoSession> =
        list().filter { it.finishedAt != null && !it.uploaded }

    /** Drops an unfinished session on this phone. Finished sessions and the NAS are left alone. */
    @Synchronized
    fun discard(session: TreinoSession) {
        if (session.finishedAt != null || session.uploaded) return
        val file = File(dir, session.fileName())
        if (file.isFile) file.delete()
    }

    @Synchronized
    fun readActive(): ActivePlan {
        if (!activeFile.isFile) return ActivePlan()
        return runCatching { json.decodeFromString<ActivePlan>(activeFile.readText()) }.getOrDefault(ActivePlan())
    }

    @Synchronized
    fun writeActive(plan: ActivePlan) {
        dir.parentFile?.mkdirs()
        activeFile.writeText(json.encodeToString(plan))
    }
}
