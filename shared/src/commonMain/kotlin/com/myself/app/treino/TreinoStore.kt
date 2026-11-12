package com.myself.app.treino

import com.myself.app.export.LisbonTime
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.listFiles
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.isAfter
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusWeeks
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.datetime.LocalDate
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class ActivePlan(
    val planId: String = GYM_PLAN_ID,
    val start: String = "2026-11-09",
    /**
     * The retired plan this one replaced, until the app has said so once. Left out of the JSON
     * while null, so the file reads as before.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val replaced: String? = null,
)

/**
 * The active plan in today's library. A plan that left the library becomes the new plan of the
 * same kind (gym or home) and keeps its start date, so the week and phase carry on; if the new
 * plan would already be over by [today], it starts again on this week's Monday.
 */
fun migrateActive(plan: ActivePlan, today: LocalDate): ActivePlan {
    if (PROGRAMS.any { it.id == plan.planId }) return plan
    // A plan of yours stays active until you delete it.
    if (CustomPlanRegistry.isLive(plan.planId)) return plan
    val next = programById(currentPlanId(plan.planId))
    val start = runCatching { LocalDate.parse(plan.start) }.getOrDefault(PLAN_START)
    val end = start.plusWeeks(next.weeks.toLong()).minusDays(1)
    val kept = if (today.isAfter(end)) today.mondayOfWeek() else start
    return ActivePlan(next.id, kept.toString(), replaced = plan.planId)
}

/** One JSON file per session under filesDir/treinos. Works with no network. */
class TreinoStore(root: Path) {
    private val dir = root / "treinos"
    private val activeFile = root / "treino-active.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    init {
        // The active plan may be one of yours: programById and readActive must know it, also in a
        // reminder or a background job that runs before any screen.
        CustomPlanRegistry.ensureLoaded(root)
    }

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

    /** The active plan, moved to the library plan of the same kind if it left the library (saved again). */
    fun readActive(today: LocalDate = LisbonTime.today()): ActivePlan = synchronized(lock) {
        if (!activeFile.isFile) return@synchronized ActivePlan()
        val stored = runCatching { json.decodeFromString<ActivePlan>(activeFile.readText()) }.getOrDefault(ActivePlan())
        val current = migrateActive(stored, today)
        if (current != stored) runCatching { activeFile.writeText(json.encodeToString(current)) }
        current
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
