package com.myself.app.treino

import com.myself.app.platform.delete
import com.myself.app.platform.fileSystem
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.randomUuid
import com.myself.app.platform.readText
import com.myself.app.platform.renameTo
import com.myself.app.platform.writeText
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
 * "Criar o meu plano": plans you build from the exercise catalogue, or copy from the gym or home
 * plan and change. They live in one JSON file on the phone (and in the backup), and become an
 * ordinary TrainingProgram at runtime, so the home card, the player, durations, reminders,
 * nutrition, history and the NAS upload treat them like the library plans.
 *
 * Each exercise keeps a copy of what it shows (name, muscles, steps, GIF) next to its catalogue
 * id. A plan therefore reads without the catalogue, and a session saved with it still finds its
 * exercises after the plan changes: through the plan while the exercise is in it, otherwise by
 * catalogue id (exerciseById).
 */

/** Plans of yours have ids that start with this; the library plans never do. */
const val CUSTOM_PLAN_PREFIX = "meu-"

/** "Sem fim": the plan runs for this many weeks, about ten years. */
const val ENDLESS_WEEKS = 520

/** The most weeks the editor offers before "Sem fim". */
const val MAX_PLAN_WEEKS = 52

@Serializable
data class CustomItem(
    /** Dataset id ("0043"): the catalogue, history and progression all key on it. */
    val exerciseId: String,
    /** What the plan shows: the catalogue's English name, or the Portuguese one of a copied library exercise. */
    val name: String,
    val datasetName: String = "",
    val target: String = "",
    val secondary: String = "",
    val equip: String = "",
    val steps: List<String> = emptyList(),
    val gif: String = "",
    val legs: Boolean = false,
    val sets: Int = 3,
    /** "8–10", "12", "8/lado", "30 s", "30 s por lado", "5 min". */
    val reps: String = "10–12",
    /** "60 s", "2 min", "—" for none. */
    val rest: String = "60 s",
    /** Effort out of 10, optional ("7", "6–7"). Copied from a library plan; empty otherwise. */
    val rpe: String = "",
    val note: String = "",
)

@Serializable
data class CustomDay(
    /** Stable id, also in the session file name (treino_<date>_<id>.json). */
    val id: String,
    /** ISO weekday, 1 = Monday … 7 = Sunday. One day per weekday. */
    val weekday: Int,
    val label: String,
    val items: List<CustomItem> = emptyList(),
    /** Easy cardio: not a gym day for nutrition and left out of the card's session length (like zone 2). */
    val easy: Boolean = false,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class CustomPlan(
    val id: String,
    val name: String,
    /** Null: "Sem fim". */
    val weeks: Int? = 12,
    val days: List<CustomDay> = emptyList(),
    /**
     * Deleted by you while sessions still use it: it leaves "Os meus planos" but stays here so those
     * sessions keep their day names and doses. Left out of the JSON while false.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val deleted: Boolean = false,
    /** The library plan it was copied from, if any. */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val copiedFrom: String? = null,
)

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

fun decodeCustomPlans(text: String): List<CustomPlan> = customJson.decodeFromString<CustomPlansFile>(text).plans

private val WEEKDAY_NAMES = listOf("Segunda", "Terça", "Quarta", "Quinta", "Sexta", "Sábado", "Domingo")
private val WEEKDAY_SHORT = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

fun weekdayName(weekday: Int): String = WEEKDAY_NAMES.getOrElse(weekday - 1) { "" }

fun weekdayShort(weekday: Int): String = WEEKDAY_SHORT.getOrElse(weekday - 1) { "" }

/** Equipment with nothing to load: a plan made only of these counts its sets in reps, like the home plan. */
private val NO_LOAD_EQUIPMENT = setOf(
    "Peso corporal", "Elástico", "Bola de pilates", "Bosu", "Rolo", "Roda abdominal", "Corda",
    "Cadeira ou banco", "Cadeira", "Parede", "Degrau", "Toalha", "Chão",
)

fun CustomItem.isTimed(): Boolean = timedWork(reps) != null || reps.contains("min")

fun CustomItem.dose(): Prescription = Prescription(sets.coerceAtLeast(1), reps, rpe, rest)

fun CustomItem.toPlanExercise(): PlanExercise = PlanExercise(
    id = exerciseId,
    pt = name,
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
    val lower = name.lowercase()
    val (sets, reps, rest) = when {
        bodyPart == "cardio" -> Triple(1, "10 min", "—")
        "stretch" in lower -> Triple(1, "30 s", "—")
        "plank" in lower || "hold" in lower || "wall sit" in lower -> Triple(3, "30 s", "45 s")
        else -> Triple(3, "10–12", "60 s")
    }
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

/** The plan at runtime: one ProgramDay per weekday, one phase, each exercise with its own dose. */
fun CustomPlan.toProgram(): TrainingProgram {
    val sorted = days.sortedBy { it.weekday }
    val programDays = sorted.map { day ->
        ProgramDay(
            id = day.id,
            label = day.label.ifBlank { "Treino" },
            weekdayName = weekdayName(day.weekday),
            // One entry per exercise: the player and the history find a logged exercise by its id.
            exercises = day.items.distinctBy { it.exerciseId }.map { it.toPlanExercise() },
            zone2 = day.easy,
        )
    }
    val pattern = (1..7).map { weekday -> sorted.indexOfFirst { it.weekday == weekday } }
    val total = weeks?.coerceIn(1, MAX_PLAN_WEEKS) ?: ENDLESS_WEEKS
    val items = days.flatMap { it.items }
    val strength = programDays.count { !it.zone2 }
    val easy = programDays.size - strength
    val program = TrainingProgram(
        id = id,
        name = name.ifBlank { "O meu plano" },
        goal = "Feito por ti",
        level = "À tua medida",
        daysPerWeek = programDays.size,
        weeks = total,
        sessionMinutes = 0,
        summary = summaryOf(sorted),
        days = programDays,
        pattern = pattern,
        phases = listOf(PhaseBand(total, "C", "")),
        home = items.isNotEmpty() && items.all { it.equip in NO_LOAD_EQUIPMENT },
        rhythmLabel = if (easy > 0 && strength > 0) "$strength dias + cardio" else null,
        custom = true,
    )
    return program.copy(sessionMinutes = programSessionSeconds(program) / 60)
}

/** "Segunda, quarta e sexta · 21 exercícios". */
private fun summaryOf(days: List<CustomDay>): String {
    if (days.isEmpty()) return "Ainda sem dias."
    val names = days.map { weekdayName(it.weekday).lowercase() }
    val when_ = if (names.size == 1) names.first() else names.dropLast(1).joinToString(", ") + " e " + names.last()
    val count = days.flatMap { it.items }.distinctBy { it.exerciseId }.size
    return "${when_.replaceFirstChar { it.uppercaseChar() }} · $count ${if (count == 1) "exercício" else "exercícios"}."
}

fun newCustomPlanId(): String = CUSTOM_PLAN_PREFIX + randomUuid().replace("-", "").take(8)

/** Short, file-name safe and unique enough: also part of every session file name. */
fun newCustomDayId(): String = "U" + randomUuid().replace("-", "").take(6)

/** "Treino A", "Treino B", …: the first letter no other day uses. */
fun nextDayLabel(days: List<CustomDay>): String {
    val used = days.map { it.label.trim() }.toSet()
    return ('A'..'Z').map { "Treino $it" }.firstOrNull { it !in used } ?: "Treino ${days.size + 1}"
}

fun blankCustomPlan(): CustomPlan = CustomPlan(id = newCustomPlanId(), name = "", weeks = 12)

/**
 * A library plan as a plan of yours: each weekday it trains, with the exercises and doses of
 * [week]'s phase. Warm-ups and stretches come along with their minutes.
 */
fun duplicateProgram(program: TrainingProgram, week: Int): CustomPlan {
    val days = program.pattern.mapIndexedNotNull { index, slot ->
        val day = program.days.getOrNull(slot) ?: return@mapIndexedNotNull null
        CustomDay(
            id = newCustomDayId(),
            weekday = index + 1,
            label = day.label,
            easy = day.zone2,
            items = exercisesFor(program, day.id, week).distinctBy { it.id }.map { exercise ->
                val rx = prescriptionFor(program, week, exercise, light = false)
                CustomItem(
                    exerciseId = exercise.id,
                    name = exercise.pt,
                    datasetName = exercise.name,
                    target = exercise.target,
                    secondary = exercise.secondary,
                    equip = exercise.equip,
                    steps = exercise.steps,
                    gif = exercise.gif,
                    legs = exercise.legs,
                    sets = rx.sets,
                    reps = rx.reps,
                    rest = rx.rest,
                    rpe = rx.rpe,
                    note = exercise.note.orEmpty(),
                )
            },
        )
    }
    return CustomPlan(
        id = newCustomPlanId(),
        name = "${program.name} (cópia)",
        weeks = if (program.weeks >= ENDLESS_WEEKS) null else program.weeks.coerceAtMost(MAX_PLAN_WEEKS),
        days = days,
        copiedFrom = program.id,
    )
}

/** A copy of [day] on [weekday], with its own id and the next free label. */
fun duplicateDay(plan: CustomPlan, day: CustomDay, weekday: Int): CustomPlan {
    val copy = day.copy(id = newCustomDayId(), weekday = weekday, label = nextDayLabel(plan.days))
    return plan.copy(days = (plan.days + copy).sortedBy { it.weekday })
}

/** The first weekday after [from] (wrapping round) that has no day yet, or null when all seven are taken. */
fun nextFreeWeekday(plan: CustomPlan, from: Int): Int? =
    (1..7).map { ((from - 1 + it) % 7) + 1 }.firstOrNull { weekday -> plan.days.none { it.weekday == weekday } }

/**
 * Reps or time as the player reads them: "8-10" → "8–10", "30s" → "30 s", "30 seg" → "30 s",
 * "5min" → "5 min", "30 s por lado" stays.
 */
fun normalizeReps(text: String): String {
    var out = text.trim().replace(Regex("\\s+"), " ")
    out = out.replace(Regex("(\\d)\\s*-\\s*(\\d)"), "$1–$2")
    out = out.replace(Regex("(\\d)\\s*(segundos|segs|seg|sec|s)\\b", RegexOption.IGNORE_CASE), "$1 s")
    out = out.replace(Regex("(\\d)\\s*(minutos|mins|min|m)\\b", RegexOption.IGNORE_CASE), "$1 min")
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
    if (plan.name.isBlank()) add("Dá um nome ao plano.")
    if (plan.days.isEmpty()) add("Escolhe pelo menos um dia da semana.")
    plan.days.sortedBy { it.weekday }.forEach { day ->
        val label = day.label.ifBlank { weekdayName(day.weekday) }
        if (day.label.isBlank()) add("Dá um nome ao dia de ${weekdayName(day.weekday).lowercase()}.")
        if (day.items.isEmpty()) add("$label ainda não tem exercícios.")
        day.items.forEach { item ->
            if (!validReps(item.reps)) add("$label: escreve as repetições ou o tempo de ${item.name}.")
            if (item.sets < 1) add("$label: ${item.name} precisa de pelo menos uma série.")
        }
    }
}

/** Every GIF the plan shows, once each. */
fun CustomPlan.gifs(): List<String> = days.flatMap { day -> day.items.map { it.gif } }.filter { it.isNotBlank() }.distinct()

private val storeLock = SynchronizedObject()

/** Your plans, in filesDir/treino-planos.json. Saving also refreshes [CustomPlanRegistry]. */
class CustomPlanStore(private val root: Path) {
    private val file = root / FILE_NAME

    /** Every plan in the file, deleted ones included. */
    fun all(): List<CustomPlan> = synchronized(storeLock) { readLocked() }

    /** The plans "Os meus planos" lists. */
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

    /** For a backup import: the backup's plans replace the phone's. */
    fun replaceAll(plans: List<CustomPlan>) {
        synchronized(storeLock) { writeLocked(plans) }
        CustomPlanRegistry.publish(root, plans)
    }

    private fun readLocked(): List<CustomPlan> {
        if (!file.isFile) return emptyList()
        return runCatching { decodeCustomPlans(file.readText()) }.getOrDefault(emptyList())
    }

    private fun writeLocked(plans: List<CustomPlan>) {
        root.mkdirs()
        val text = encodeCustomPlans(plans)
        val tmp = root / "$FILE_NAME.tmp"
        tmp.writeText(text)
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    companion object {
        const val FILE_NAME = "treino-planos.json"
    }
}

/**
 * Your plans as TrainingPrograms, for `programById` and the other lookups that have no context.
 * Any TreinoStore loads it for its folder (at app start, in a background job, in a reminder), and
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

    /** A plan of yours that is still in "Os meus planos". */
    fun isLive(id: String): Boolean = synchronized(lock) { definitions[id]?.deleted == false }

    /** The plans "Os meus planos" lists, as programs. */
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
