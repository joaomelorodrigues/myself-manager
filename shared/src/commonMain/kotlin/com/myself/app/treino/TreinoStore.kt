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
    val planId: String,
    val start: String = "2026-11-09",
    /**
     * The retired plan this one replaced, until the app has said so once. Left out of the JSON
     * while null, so the file reads as before.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val replaced: String? = null,
)

/**
 * How "no plan" is written in treino-active.json: an empty id. It is a choice, kept as such, so
 * workouts already on the phone do not bring a plan back (see [TreinoStore.readActive]).
 */
private val NO_PLAN = ActivePlan(planId = "", start = "")

/**
 * The active plan in today's library, or null when there is none to train. A plan that left the
 * library becomes the new plan of the same kind (gym or home) and keeps its start date, so the
 * week and phase carry on; if the new plan would already be over by [today], it starts again on
 * this week's Monday. A plan of yours that is gone (deleted, or not on this phone) and an id the
 * app never had leave no plan: never the gym plan in their place.
 */
fun migrateActive(plan: ActivePlan, today: LocalDate): ActivePlan? {
    if (PROGRAMS.any { it.id == plan.planId }) return plan
    // A plan of yours stays active until you delete it.
    if (CustomPlanRegistry.isLive(plan.planId)) return plan
    val retired = LEGACY_PROGRAMS.firstOrNull { it.id == plan.planId } ?: return null
    val next = programById(if (retired.home) HOME_PLAN_ID else GYM_PLAN_ID)
    val start = runCatching { LocalDate.parse(plan.start) }.getOrDefault(PLAN_START)
    val end = start.plusWeeks(next.weeks.toLong()).minusDays(1)
    val kept = if (today.isAfter(end)) today.mondayOfWeek() else start
    return ActivePlan(next.id, kept.toString(), replaced = plan.planId)
}

/**
 * The plan of a phone that has workouts but no treino-active.json. Until a fresh install started
 * without a plan, the app trained the gym plan from 9 November and only wrote that file when you
 * picked a plan: those phones carry on with the plan of their latest workout, in today's library
 * (the gym plan for the first workouts), from that same start. No workouts: no plan.
 */
internal fun planFromSessions(sessions: List<TreinoSession>): ActivePlan? {
    val latest = sessions.maxByOrNull { it.date + it.day } ?: return null
    val id = currentPlanId(latest.planId)
    val known = PROGRAMS.any { it.id == id } || CustomPlanRegistry.isLive(id)
    return ActivePlan(if (known) id else GYM_PLAN_ID, PLAN_START.toString())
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
     * of yours was deleted, or a backup made without a plan. A plan that left the library moves
     * to the library plan of the same kind (saved again).
     *
     * With no file yet, the choice is made once and saved: the plan of the workouts already on
     * the phone (an update from before "no plan" existed), or none.
     */
    fun readActive(today: LocalDate = LisbonTime.today()): ActivePlan? = synchronized(lock) {
        val stored = if (activeFile.isFile) {
            runCatching { json.decodeFromString<ActivePlan>(activeFile.readText()) }.getOrNull()
        } else {
            null
        }
        val chosen = stored ?: (planFromSessions(listLocked()) ?: NO_PLAN).also { runCatching { writeActiveLocked(it) } }
        if (chosen.planId.isEmpty()) return@synchronized null
        val current = migrateActive(chosen, today) ?: return@synchronized null
        if (current != chosen) runCatching { writeActiveLocked(current) }
        current
    }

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
