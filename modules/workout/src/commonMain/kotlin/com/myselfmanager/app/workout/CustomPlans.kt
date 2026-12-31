package com.myselfmanager.app.workout

import com.myselfmanager.app.migration.englishPlanName
import com.myselfmanager.app.migration.inEnglish
import com.myselfmanager.app.migration.migrateLegacyFiles
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.fileSystem
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.randomUuid
import com.myselfmanager.app.server.ranked
import com.myselfmanager.app.sharelink.ExerciseDose
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.platform.writeTextAtomically
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/*
 * Your plan, built from the exercise catalogue: a list of workouts (Workout A, B, C…) with no
 * weekdays, you pick the workout each time. There is one plan, always the current one, with no
 * name or length to set. It lives in one JSON file on the phone (and in the backup), and becomes
 * an ordinary TrainingProgram at runtime, so the home card, the player, durations, reminders,
 * history and the upload to the server read it as before. The file can hold older plans (from when there
 * were several, or deleted ones kept for their workouts); only the current one is shown.
 *
 * Each exercise keeps a copy of what it shows (name, muscles, steps, GIF) next to its catalogue
 * id. A plan therefore reads without the catalogue, and a session saved with it still finds its
 * exercises after the plan changes: through the plan while the exercise is in it, otherwise by
 * catalogue id (exerciseById).
 */

/** Plans of yours have ids that start with this; the library plans never do. */
const val CUSTOM_PLAN_PREFIX = "my-"

/** "No end": the plan runs for this many weeks, about ten years. */
const val ENDLESS_WEEKS = 520

@Serializable
data class CustomItem(
    /** Dataset id ("0043"): the catalogue, history and progression all key on it. */
    val exerciseId: String,
    /** What the plan shows: the catalogue's name, or the library's name of a copied library exercise. */
    val name: String,
    val datasetName: String = "",
    val target: String = "",
    val secondary: String = "",
    val equip: String = "",
    val steps: List<String> = emptyList(),
    val gif: String = "",
    val legs: Boolean = false,
    val sets: Int = 3,
    /** "8–10", "12", "8/side", "30 s", "30 s per side", "5 min". */
    val reps: String = "10–12",
    /** "60 s", "2 min", "—" for none. */
    val rest: String = "60 s",
    /** Effort out of 10, optional ("7", "6–7"). Copied from a library plan; empty otherwise. */
    val rpe: String = "",
    val note: String = "",
)

/**
 * One workout of the plan. The list order is the plan's order, which the suggestion follows (after
 * A comes B). Files from before workouts left the weekdays carry a "weekday" too, which is ignored.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CustomDay(
    /** Stable id, also in the session file name (workout_<date>_<id>.json). */
    val id: String,
    val label: String,
    val items: List<CustomItem> = emptyList(),
    /** Its place in the plan, so moving one sends only that one to the server. Null before it was ever sent. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val pos: Double? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CustomPlan(
    val id: String,
    val name: String,
    /** Null: "No end". */
    val weeks: Int? = 12,
    val days: List<CustomDay> = emptyList(),
    /**
     * Deleted while sessions still use it (from when there were several plans): it stays here so
     * those sessions keep their day names and doses. Left out of the JSON while false.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val deleted: Boolean = false,
    /** The library plan it was copied from, if any. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val copiedFrom: String? = null,
) {
    val live: Boolean get() = !deleted && days.isNotEmpty()
}

@Serializable
data class CustomPlansFile(
    val version: Int = 1,
    val plans: List<CustomPlan> = emptyList(),
)

private val customJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
}

fun encodeCustomPlans(plans: List<CustomPlan>): String = customJson.encodeToString(CustomPlansFile(plans = plans))

/** The plans in the file; older ones get the English names the app writes now. */
fun decodeCustomPlans(text: String): List<CustomPlan> =
    customJson.decodeFromString<CustomPlansFile>(text).plans.map { plan ->
        plan.inEnglish().let { it.copy(name = englishPlanName(it.name, PLAN_NAME)) }
    }

/** Equipment with nothing to load: a plan made only of these counts its sets in reps, like the home plan. */
private val NO_LOAD_EQUIPMENT = setOf(
    "Body weight", "Band", "Stability ball", "Bosu", "Foam roller", "Ab wheel", "Rope",
    "Chair or bench", "Chair", "Wall", "Step", "Towel", "Floor",
)

fun CustomItem.isTimed(): Boolean = timedWork(reps) != null || reps.contains("min")

fun CustomItem.dose(): Prescription = Prescription(sets.coerceAtLeast(1), reps, rpe, rest)

fun CustomItem.toPlanExercise(): PlanExercise = PlanExercise(
    id = exerciseId,
    title = name,
    name = datasetName.ifBlank { name },
    target = target,
    secondary = secondary,
    equip = equip,
    role = Role.S,
    repNote = null,
    steps = steps,
    gif = gif,
    substitute = Substitute(exerciseId, name, datasetName.ifBlank { name }, equip, gif),
    legs = legs,
    timed = isTimed(),
    dose = dose(),
    note = note.takeIf { it.isNotBlank() },
)

/** A catalogue exercise as a new item of your plan, with a dose that suits its kind. */
fun CatalogExercise.toCustomItem(): CustomItem {
    val (sets, reps, rest) = ExerciseDose.of(bodyPart, name)
    return CustomItem(
        exerciseId = id,
        name = title,
        datasetName = name,
        target = targetLabel(target),
        secondary = secondaryLabel(),
        equip = equipmentLabel(equipment),
        steps = steps,
        gif = gif,
        legs = isLegs(),
        sets = sets,
        reps = reps,
        rest = rest,
    )
}

/** The plan at runtime: one ProgramDay per workout, in order, one phase, each exercise with its own dose. */
fun CustomPlan.toProgram(): TrainingProgram {
    val programDays = days.map { day ->
        ProgramDay(
            id = day.id,
            label = day.label.ifBlank { "Workout" },
            // One entry per exercise: the player and the history find a logged exercise by its id.
            exercises = day.items.distinctBy { it.exerciseId }.map { it.toPlanExercise() },
        )
    }
    // The plan never ends: it is always the current one. [CustomPlan.weeks] of older files is ignored.
    val total = ENDLESS_WEEKS
    val items = days.flatMap { it.items }
    val program = TrainingProgram(
        id = id,
        name = name.ifBlank { PLAN_NAME },
        goal = "Made by you",
        level = "Made to measure",
        daysPerWeek = programDays.size,
        weeks = total,
        sessionMinutes = 0,
        summary = summaryOf(days),
        days = programDays,
        phases = listOf(PhaseBand(total, "C", "")),
        home = items.isNotEmpty() && items.all { it.equip in NO_LOAD_EQUIPMENT },
        rhythmLabel = workoutCount(programDays.size),
        custom = true,
    )
    return program.copy(sessionMinutes = programSessionSeconds(program) / 60)
}

/** "1 workout", "3 workouts". */
fun workoutCount(count: Int): String = if (count == 1) "1 workout" else "$count workouts"

/** "3 workouts · 21 exercises". */
private fun summaryOf(days: List<CustomDay>): String {
    if (days.isEmpty()) return "No workouts yet."
    val count = days.flatMap { it.items }.distinctBy { it.exerciseId }.size
    return "${workoutCount(days.size)} · $count ${if (count == 1) "exercise" else "exercises"}."
}

fun newCustomPlanId(): String = CUSTOM_PLAN_PREFIX + randomUuid().replace("-", "").take(8)

/** Short, file-name safe and unique enough: also part of every session file name. */
fun newCustomDayId(): String = "U" + randomUuid().replace("-", "").take(6)

/** "Workout A", "Workout B", …: the first letter no other workout uses. */
fun nextDayLabel(days: List<CustomDay>): String {
    val used = days.map { it.label.trim() }.toSet()
    return ('A'..'Z').map { "Workout $it" }.firstOrNull { it !in used } ?: "Workout ${days.size + 1}"
}

/** The name a plan gets: there is only one, and it is not shown. */
const val PLAN_NAME = "My plan"

/** A new plan starts with one empty workout, "Workout A", ready for its exercises. */
fun blankCustomPlan(): CustomPlan =
    CustomPlan(id = newCustomPlanId(), name = PLAN_NAME, weeks = null, days = listOf(CustomDay(id = newCustomDayId(), label = "Workout A")))

/** A copy of [day] right after it, with its own id and the next free label. */
fun duplicateDay(plan: CustomPlan, day: CustomDay): CustomPlan {
    val index = plan.days.indexOfFirst { it.id == day.id }
    if (index < 0) return plan
    val copy = day.copy(id = newCustomDayId(), label = nextDayLabel(plan.days))
    return plan.copy(days = plan.days.toMutableList().also { it.add(index + 1, copy) })
}

/** The workouts with a place each that agrees with the order they are in. */
fun CustomPlan.ranked(): CustomPlan = copy(days = days.ranked({ id }, { it.pos }) { day, pos -> day.copy(pos = pos) })

/**
 * There is one plan: when [current] takes the place of [before] (this phone's own, when it joins an
 * account that has one already), the workouts [before] has and [current] hasn't go at its end, under
 * ids of their own. [before] stays, deleted, for the names of the workouts done with it.
 */
fun List<CustomPlan>.joining(before: String, current: String): List<CustomPlan> {
    val old = firstOrNull { it.id == before && it.live } ?: return this
    val new = firstOrNull { it.id == current } ?: return this
    val here = new.days.map { it.label to it.items }.toSet()
    val added = old.days.filter { it.label to it.items !in here }.map { it.copy(id = newCustomDayId(), pos = null) }
    return map { plan ->
        when (plan.id) {
            current -> plan.copy(days = plan.days + added).ranked()
            before -> plan.copy(deleted = true)
            else -> plan
        }
    }
}

/**
 * Reps or time as the player reads them: "8-10" → "8–10", "30s" → "30 s", "30 sec" → "30 s",
 * "5min" → "5 min", "30 s per side" stays.
 */
fun normalizeReps(text: String): String {
    var out = text.trim().replace(Regex("\\s+"), " ")
    out = out.replace(Regex("(\\d)\\s*-\\s*(\\d)"), "$1–$2")
    out = out.replace(Regex("(\\d)\\s*(seconds|second|secs|sec|s)\\b", RegexOption.IGNORE_CASE), "$1 s")
    out = out.replace(Regex("(\\d)\\s*(minutes|minute|mins|min|m)\\b", RegexOption.IGNORE_CASE), "$1 min")
    return out
}

/** Rest as the timer reads it: "90" → "90 s", "2min" → "2 min", "" or "0" → "—" (none). */
fun normalizeRest(text: String): String {
    val trimmed = text.trim()
    if (trimmed.isEmpty() || trimmed == "—" || trimmed == "-" || trimmed == "0") return "—"
    val reps = normalizeReps(trimmed)
    return if (Regex("^\\d+(–\\d+)?$").matches(reps)) "$reps s" else reps
}

/** True when the player can read [reps]: it has a number of repetitions, seconds or minutes. */
fun validReps(reps: String): Boolean = Regex("\\d").containsMatchIn(reps)

/** What still stops the plan from being saved, in plain words. Empty when it can be saved. */
fun planProblems(plan: CustomPlan): List<String> = buildList {
    if (plan.days.isEmpty()) add("Add at least one workout.")
    plan.days.forEachIndexed { index, day ->
        val label = day.label.ifBlank { "Workout ${index + 1}" }
        if (day.label.isBlank()) add("Give workout ${index + 1} a name.")
        if (day.items.isEmpty()) add("$label has no exercises yet.")
        day.items.forEach { item ->
            if (!validReps(item.reps)) add("$label: write the reps or time for ${item.name}.")
            if (item.sets < 1) add("$label: ${item.name} needs at least one set.")
        }
    }
}

/** Every GIF the plan shows, once each. */
fun CustomPlan.gifs(): List<String> = days.flatMap { day -> day.items.map { it.gif } }.filter { it.isNotBlank() }.distinct()

private val storeLock = SynchronizedObject()

/** Your plans, in filesDir/workout-plans.json. Saving also refreshes [CustomPlanRegistry]. */
class CustomPlanStore(private val root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val file = root / FILE_NAME

    /** Every plan in the file, deleted ones included. */
    fun all(): List<CustomPlan> = synchronized(storeLock) { readLocked() }

    /** The plans not deleted. */
    fun live(): List<CustomPlan> = all().filter { !it.deleted }

    fun find(id: String): CustomPlan? = all().firstOrNull { it.id == id }

    fun save(plan: CustomPlan) {
        val plans = synchronized(storeLock) {
            val current = readLocked()
            val next = if (current.any { it.id == plan.id }) current.map { if (it.id == plan.id) plan else it } else current + plan
            writeLocked(next)
            next
        }
        CustomPlanRegistry.publish(root, plans)
    }

    /**
     * Removes the plan. When [keepForHistory] (saved sessions use it), it stays in the file marked
     * deleted, so those sessions keep their day names and doses.
     */
    fun delete(id: String, keepForHistory: Boolean) {
        val plans = synchronized(storeLock) {
            val current = readLocked()
            val next = if (keepForHistory) {
                current.map { if (it.id == id) it.copy(deleted = true) else it }
            } else {
                current.filter { it.id != id }
            }
            writeLocked(next)
            next
        }
        CustomPlanRegistry.publish(root, plans)
    }

    /** [change] made to the plans as they are now, with nothing else writing them meanwhile. */
    fun update(change: (List<CustomPlan>) -> List<CustomPlan>) {
        val plans = synchronized(storeLock) {
            val current = readLocked()
            change(current).takeIf { it != current }?.also(::writeLocked)
        }
        if (plans != null) CustomPlanRegistry.publish(root, plans)
    }

    /** False when there is a file the app can't read (damaged): what [all] says is then not what the person has. */
    fun readable(): Boolean = synchronized(storeLock) { !file.isFile || runCatching { decodeCustomPlans(file.readText()) }.isSuccess }

    /** For a backup import: the backup's plans replace the phone's. */
    fun replaceAll(plans: List<CustomPlan>) {
        synchronized(storeLock) { writeLocked(plans) }
        CustomPlanRegistry.publish(root, plans)
    }

    private fun readLocked(): List<CustomPlan> {
        if (!file.isFile) return emptyList()
        return runCatching { decodeCustomPlans(file.readText()) }.getOrDefault(emptyList())
    }

    private fun writeLocked(plans: List<CustomPlan>) = file.writeTextAtomically(encodeCustomPlans(plans))

    companion object {
        const val FILE_NAME = "workout-plans.json"
    }
}

/**
 * Your plans as TrainingPrograms, for `programById` and the other lookups that have no context.
 * Any WorkoutStore loads it for its folder (at app start, in a background job, in a reminder), and
 * CustomPlanStore refreshes it on every save, delete and import. [plans] lets the screens follow.
 */
object CustomPlanRegistry {
    private val lock = SynchronizedObject()
    private var source: Pair<FileSystem, Path>? = null
    private var programs: Map<String, TrainingProgram> = emptyMap()
    private var definitions: Map<String, CustomPlan> = emptyMap()
    private val _plans = MutableStateFlow<List<CustomPlan>>(emptyList())

    /** Every plan in the file, deleted ones included (filter on [CustomPlan.deleted]). */
    val plans: StateFlow<List<CustomPlan>> = _plans.asStateFlow()

    /** Loads the plans in [root] unless they are already loaded from there. */
    fun ensureLoaded(root: Path) {
        val loaded = synchronized(lock) { source?.let { it.first === fileSystem && it.second == root } == true }
        if (!loaded) reload(root)
    }

    fun reload(root: Path) {
        val plans = CustomPlanStore(root).all()
        publish(root, plans)
    }

    internal fun publish(root: Path, plans: List<CustomPlan>) {
        val converted = plans.associate { plan -> plan.id to runCatching { plan.toProgram() }.getOrNull() }
            .filterValues { it != null }
            .mapValues { it.value!! }
        synchronized(lock) {
            source = fileSystem to root
            programs = converted
            definitions = plans.associateBy { it.id }
        }
        _plans.value = plans
    }

    /** A plan of yours by id, deleted ones included. */
    fun program(id: String): TrainingProgram? {
        if (!id.startsWith(CUSTOM_PLAN_PREFIX)) return null
        return synchronized(lock) { programs[id] }
    }

    fun definition(id: String): CustomPlan? = synchronized(lock) { definitions[id] }

    /** A plan of yours to train: not deleted, and with a workout in it (another phone may have removed them all). */
    fun isLive(id: String): Boolean = synchronized(lock) { definitions[id]?.live == true }

    /** Your plan when workout-active.json does not name it: the first one not deleted, or null. */
    fun firstLive(): CustomPlan? = synchronized(lock) { _plans.value.firstOrNull { it.live } }

    /** The plans not deleted, as programs. */
    fun livePrograms(): List<TrainingProgram> = synchronized(lock) {
        definitions.values.filter { !it.deleted }.mapNotNull { programs[it.id] }
    }

    /** An exercise any plan of yours uses, by dataset id. */
    fun exercise(id: String): PlanExercise? = synchronized(lock) {
        programs.values.asSequence().flatMap { it.days.asSequence() }.flatMap { it.exercises.asSequence() }.firstOrNull { it.id == id }
    }

    /** Forgets everything (tests). */
    fun clear() {
        synchronized(lock) {
            source = null
            programs = emptyMap()
            definitions = emptyMap()
        }
        _plans.value = emptyList()
    }
}
