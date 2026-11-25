package com.myself.app.treino

import com.myself.app.export.LisbonTime
import com.myself.app.platform.delete
import com.myself.app.platform.isFile
import com.myself.app.platform.listFiles
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path

/** The plan being trained and the day it started (its weeks count from there). */
@Serializable
data class ActivePlan(
    val planId: String,
    val start: String = "2026-11-09",
)

/**
 * How "no plan" is written in treino-active.json: an empty id. It is a choice, kept as such, so
 * workouts already on the phone do not bring a plan back (see [TreinoStore.readActive]).
 */
private val NO_PLAN = ActivePlan(planId = "", start = "")

/**
 * The active plan, or null when there is none to train. Only plans of yours can be trained: one
 * stays active until you delete it. The ready-made gym and home plans left the app, so a phone that
 * still had one active (or an older retired plan, or an id the app never had) is left without a
 * plan; its workouts stay in the history.
 */
fun migrateActive(plan: ActivePlan, @Suppress("UNUSED_PARAMETER") today: LocalDate): ActivePlan? =
    plan.takeIf { CustomPlanRegistry.isLive(it.planId) }

/**
 * The plan of a phone that has workouts but no treino-active.json (an update from before "no
 * plan" existed): the plan of the latest workout while it is a plan of yours, otherwise none.
 */
internal fun planFromSessions(sessions: List<TreinoSession>): ActivePlan? {
    val latest = sessions.maxByOrNull { it.date + it.day } ?: return null
    if (!CustomPlanRegistry.isLive(latest.planId)) return null
    return ActivePlan(latest.planId, PLAN_START.toString())
}

/** The plan to train for [this], or null when the app does not know it. Never another plan in its place. */
fun ActivePlan.program(): TrainingProgram? = findProgram(planId)

/** The day the plan started; the library's first Monday when the file has no readable date. */
fun ActivePlan.startDate(): LocalDate = runCatching { LocalDate.parse(start) }.getOrDefault(PLAN_START)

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

    /**
     * The plan being trained, or null when there is none: a fresh install, after the active plan
     * of yours was deleted, or a backup made without a plan. A ready-made plan that was active
     * leaves no plan.
     *
     * With no file yet, the choice is made once and saved: the plan of the workouts already on
     * the phone (an update from before "no plan" existed), or none.
     */
    fun readActive(today: LocalDate = LisbonTime.today()): ActivePlan? = synchronized(lock) {
        val chosen = storedActiveLocked() ?: (planFromSessions(listLocked()) ?: NO_PLAN).also { runCatching { writeActiveLocked(it) } }
        if (chosen.planId.isEmpty()) return@synchronized null
        migrateActive(chosen, today)
    }

    /**
     * [readActive] without ever writing the file. For readers that run beside the screens (the
     * watch link): a first-time choice written from there could land after the plan you just
     * started and undo it.
     */
    fun peekActive(today: LocalDate = LisbonTime.today()): ActivePlan? = synchronized(lock) {
        val chosen = storedActiveLocked() ?: planFromSessions(listLocked()) ?: return@synchronized null
        if (chosen.planId.isEmpty()) return@synchronized null
        migrateActive(chosen, today)
    }

    private fun storedActiveLocked(): ActivePlan? =
        if (activeFile.isFile) runCatching { json.decodeFromString<ActivePlan>(activeFile.readText()) }.getOrNull() else null

    /** Saves the plan to train; null saves "no plan". */
    fun writeActive(plan: ActivePlan?) {
        synchronized(lock) { writeActiveLocked(plan ?: NO_PLAN) }
    }

    private fun writeActiveLocked(plan: ActivePlan) {
        activeFile.parent?.mkdirs()
        activeFile.writeText(json.encodeToString(plan))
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
