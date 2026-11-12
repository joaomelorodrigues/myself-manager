package com.myself.app.treino

import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.listFiles
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path

@Serializable
data class ActivePlan(
    val planId: String = "corpo-12",
    val start: String = "2026-11-09",
)

/** One JSON file per session under filesDir/treinos. Works with no network. */
class TreinoStore(root: Path) {
    private val dir = root / "treinos"
    private val activeFile = root / "treino-active.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun list(): List<TreinoSession> = synchronized(lock) { listLocked() }

    fun find(date: String, day: String): TreinoSession? = synchronized(lock) {
        listLocked().firstOrNull { it.date == date && it.day == day }
    }

    fun replaceAll(sessions: List<TreinoSession>) {
        synchronized(lock) {
            dir.mkdirs()
            dir.listFiles()?.forEach { file -> if (file.isFile) file.delete() }
            sessions.forEach { saveLocked(it) }
        }
    }

    fun save(session: TreinoSession) {
        synchronized(lock) { saveLocked(session) }
    }

    fun pending(): List<TreinoSession> = synchronized(lock) {
        listLocked().filter { it.finishedAt != null && !it.uploaded }
    }

    /** Drops an unfinished session on this phone. Finished sessions and the NAS are left alone. */
    fun discard(session: TreinoSession) {
        if (session.finishedAt != null || session.uploaded) return
        synchronized(lock) {
            val file = dir / session.fileName()
            if (file.isFile) file.delete()
        }
    }

    fun readActive(): ActivePlan = synchronized(lock) {
        if (!activeFile.isFile) return@synchronized ActivePlan()
        runCatching { json.decodeFromString<ActivePlan>(activeFile.readText()) }.getOrDefault(ActivePlan())
    }

    fun writeActive(plan: ActivePlan) {
        synchronized(lock) {
            dir.parent?.mkdirs()
            activeFile.writeText(json.encodeToString(plan))
        }
    }

    private fun listLocked(): List<TreinoSession> {
        val files = dir.listFiles()?.filter { file -> file.isFile && file.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { decodeTreinoSession(file.readText()) }.getOrNull()
        }.sortedByDescending { it.date + it.day }
    }

    private fun saveLocked(session: TreinoSession) {
        dir.mkdirs()
        val file = dir / session.fileName()
        val text = session.encode()
        val tmp = dir / (file.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }
}
