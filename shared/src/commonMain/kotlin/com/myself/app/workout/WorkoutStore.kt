package com.myself.app.workout

import com.myself.app.export.LisbonTime
import com.myself.app.migration.inEnglish
import com.myself.app.migration.migrateLegacyFiles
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

/** The plan being trained and the day it started. */
@Serializable
data class ActivePlan(
    val planId: String,
    val start: String = "2026-11-09",
)

/** How "no plan" is written in workout-active.json (an empty id): your plan, if any, takes its place. */
private val NO_PLAN = ActivePlan(planId = "", start = "")

/**
 * The plan in workout-active.json while it is a plan of yours, otherwise null. The ready-made gym
 * and home plans left the app, so a phone that still had one active (or an older retired plan, or
 * an id the app never had) falls back to your plan; its workouts stay in the history.
 */
fun migrateActive(plan: ActivePlan, @Suppress("UNUSED_PARAMETER") today: LocalDate): ActivePlan? =
    plan.takeIf { CustomPlanRegistry.isLive(it.planId) }

/** The plan to train for [this], or null when the app does not know it. Never another plan in its place. */
fun ActivePlan.program(): TrainingProgram? = findProgram(planId)

/** The day the plan started; the library's first Monday when the file has no readable date. */
fun ActivePlan.startDate(): LocalDate = runCatching { LocalDate.parse(start) }.getOrDefault(PLAN_START)

/** One JSON file per session under filesDir/workouts. Works with no network. */
class WorkoutStore(root: Path) {
    private val dir = root / "workouts"
    private val activeFile = root / "workout-active.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    init {
        migrateLegacyFiles(root)
        // The active plan may be one of yours: programById and readActive must know it, also in a
        // reminder or a background job that runs before any screen.
        CustomPlanRegistry.ensureLoaded(root)
    }

    fun list(): List<WorkoutSession> = synchronized(lock) { listLocked() }

    fun find(date: String, day: String): WorkoutSession? = synchronized(lock) {
        listLocked().firstOrNull { it.date == date && it.day == day }
    }

    fun replaceAll(sessions: List<WorkoutSession>) {
        synchronized(lock) {
            dir.mkdirs()
            dir.listFiles()?.forEach { file -> if (file.isFile) file.delete() }
            sessions.forEach { saveLocked(it) }
        }
    }

    fun save(session: WorkoutSession) {
        synchronized(lock) { saveLocked(session) }
    }

    fun pending(): List<WorkoutSession> = synchronized(lock) {
        listLocked().filter { it.finishedAt != null && !it.uploaded }
    }

    /** Drops an unfinished session on this phone. Finished sessions and the NAS are left alone. */
    fun discard(session: WorkoutSession) {
        if (session.finishedAt != null || session.uploaded) return
        synchronized(lock) {
            val file = dir / session.fileName()
            if (file.isFile) file.delete()
        }
    }

    /**
     * Your plan, always the current one, or null before you make it. workout-active.json names it
     * (and the day it started); when it names none, or a plan that is gone, your plan takes its
     * place from [today] and the file says so from then on.
     */
    fun readActive(today: LocalDate = LisbonTime.today()): ActivePlan? = synchronized(lock) {
        storedPlanLocked(today) ?: fallbackLocked(today)?.also { runCatching { writeActiveLocked(it) } }
    }

    /**
     * [readActive] without ever writing the file. For readers that run beside the screens (the
     * watch link), so a write from there never lands over the editor's.
     */
    fun peekActive(today: LocalDate = LisbonTime.today()): ActivePlan? = synchronized(lock) {
        storedPlanLocked(today) ?: fallbackLocked(today)
    }

    private fun storedPlanLocked(today: LocalDate): ActivePlan? =
        storedActiveLocked()?.takeIf { it.planId.isNotEmpty() }?.let { migrateActive(it, today) }

    private fun fallbackLocked(today: LocalDate): ActivePlan? =
        CustomPlanRegistry.firstLive()?.let { ActivePlan(it.id, today.toString()) }

    private fun storedActiveLocked(): ActivePlan? =
        if (activeFile.isFile) runCatching { json.decodeFromString<ActivePlan>(activeFile.readText()).inEnglish() }.getOrNull() else null

    /** Saves the plan to train; null clears it (your plan, if any, takes its place). */
    fun writeActive(plan: ActivePlan?) {
        synchronized(lock) { writeActiveLocked(plan ?: NO_PLAN) }
    }

    private fun writeActiveLocked(plan: ActivePlan) {
        activeFile.parent?.mkdirs()
        activeFile.writeText(json.encodeToString(plan))
    }

    private fun listLocked(): List<WorkoutSession> {
        val files = dir.listFiles()?.filter { file -> file.isFile && file.name.endsWith(".json") } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching { decodeWorkoutSession(file.readText()) }.getOrNull()
        }.sortedByDescending { it.date + it.day }
    }

    private fun saveLocked(session: WorkoutSession) {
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
