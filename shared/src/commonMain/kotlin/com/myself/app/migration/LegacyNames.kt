package com.myself.app.migration

import com.myself.app.lists.ListsFile
import com.myself.app.mind.MIND_FOLDER
import com.myself.app.mind.MindFile
import com.myself.app.nutri.DayChoice
import com.myself.app.nutri.FREE_MODE
import com.myself.app.nutri.NUTRI_FILE
import com.myself.app.nutri.NUTRI_FOLDER
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.Prefs
import com.myself.app.platform.delete
import com.myself.app.platform.exists
import com.myself.app.platform.fileSystem
import com.myself.app.platform.isDirectory
import com.myself.app.platform.listFiles
import com.myself.app.platform.mkdirs
import com.myself.app.platform.preferences
import com.myself.app.platform.renameTo
import com.myself.app.tasks.TasksFile
import com.myself.app.workout.ActivePlan
import com.myself.app.workout.CustomPlan
import com.myself.app.workout.WORKOUT_FILE_PREFIX
import com.myself.app.workout.WORKOUT_FOLDER
import com.myself.app.workout.WorkoutBackup
import com.myself.app.workout.WorkoutSession
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.Path

/*
 * The names this app saved in Portuguese until December 2026, and the English names it uses now.
 *
 * Files and folders on the phone, preference keys, ids inside saved data, backups and the app's
 * folders on the NAS that still carry an old name are moved or read through here, so data from an
 * older version keeps working. No other file knows the old names. Once no phone, backup or NAS
 * folder has them any more, this file and its callers can go.
 */

// ---------------------------------------------------------------- Files on the phone

/** Old path → new path, under the app's files folder, in order. A folder moves whole. */
private val FILE_MOVES = listOf(
    "treinos" to "workouts",
    "treino-active.json" to "workout-active.json",
    "treino-planos.json" to "workout-plans.json",
    "tarefas" to "tasks",
    "tasks/tarefas.json" to "tasks/tasks.json",
    "listas" to "lists",
    "lists/listas.json" to "lists/lists.json",
    "listas-capas" to "list-covers",
    "saude-cache" to "vitals-cache",
    "rede" to "network",
    "mente" to "mind",
    "nutri/plano_nutricao.json" to "nutri/nutrition_plan.json",
)

/** Workout files were `treino_<date>_<day>.json`; they are `workout_<date>_<day>.json` now. */
private const val OLD_WORKOUT_FILE_PREFIX = "treino_"

private val filesLock = SynchronizedObject()
private val filesDone = mutableListOf<Pair<FileSystem, Path>>()

/**
 * Moves what an older version saved under [root] to its English name. Every store calls it before
 * it reads; it does the work once per folder while the app runs. Where the new name already
 * exists, the old file is left alone, so nothing is ever overwritten.
 */
fun migrateLegacyFiles(root: Path) {
    synchronized(filesLock) {
        val system = fileSystem
        if (filesDone.any { it.first === system && it.second == root }) return
        filesDone += system to root
        FILE_MOVES.forEach { (old, new) -> runCatching { move(root / old, root / new) } }
        runCatching { renamePrefixed(root / "workouts", OLD_WORKOUT_FILE_PREFIX, WORKOUT_FILE_PREFIX) }
    }
}

private fun move(from: Path, to: Path) {
    if (!from.exists()) return
    if (!to.exists()) {
        to.parent?.mkdirs()
        if (from.renameTo(to)) return
    }
    // Both are there (or the move failed): a folder's entries go across one by one.
    if (from.isDirectory && to.isDirectory) {
        from.listFiles().orEmpty().forEach { child -> move(child, to / child.name) }
        if (from.listFiles().isNullOrEmpty()) from.delete()
    }
}

private fun renamePrefixed(dir: Path, old: String, new: String) {
    dir.listFiles()?.filter { it.name.startsWith(old) }?.forEach { file ->
        val target = dir / (new + file.name.removePrefix(old))
        if (!target.exists()) file.renameTo(target)
    }
}

// ---------------------------------------------------------------- Ids inside saved data

private val MIND_IDS = mapOf(
    "campo" to "visual-field",
    "troca" to "task-switch",
    "rotacao" to "rotation",
    "recordar" to "recall",
    "respirar" to "breathe",
    "maos" to "hands",
    "contas" to "arithmetic",
    "mudanca" to "change-detection",
    "raciocinio" to "reasoning",
    "rostos" to "faces",
    "prospetiva" to "prospective",
    "abrir" to "open-monitoring",
    "gratidao" to "gratitude",
    "escrita" to "expressive-writing",
    "jogo-tom" to "game-tone",
    "jogo-intruso" to "game-odd-one-out",
    "jogo-chuva" to "game-rain",
    "jogo-eco" to "game-echo",
    "jogo-ponteiro" to "game-clock-hand",
)

private val LIST_KINDS = mapOf(
    "filmes" to "movies",
    "livros" to "books",
    "jogos" to "games",
    "musica" to "music",
    "outro" to "other",
)

private val LIST_STATES = mapOf(
    "quero" to "wanted",
    "agora" to "ongoing",
    "feito" to "done",
    "parei" to "dropped",
)

private val LIST_SORTS = mapOf(
    "recentes" to "recent",
    "titulo" to "title",
    "ano" to "year",
    "nota" to "rating",
)

private val LIST_SOURCES = mapOf(
    "tmdb-filme" to "tmdb-movie",
    "tmdb-serie" to "tmdb-series",
)

private val TASK_REPEATS = mapOf(
    "dia" to "daily",
    "semana" to "weekly",
    "mes" to "monthly",
    "ano" to "yearly",
)

private val TASK_PRIORITIES = mapOf(
    "alta" to "high",
    "media" to "medium",
    "baixa" to "low",
)

/** The ready-made plans that left the app; their workouts still name them. */
private val PLAN_IDS = mapOf(
    "ginasio-12" to "gym-12",
    "casa-12" to "home-12",
    "corpo-12" to "full-body-12",
    "forca-5x5" to "strength-5x5",
    "semana-ocupada" to "busy-week",
    "casa-corpo" to "home-full-body",
    "casa-forca" to "home-strength",
    "casa-hiit" to "home-hiit",
    "casa-core" to "home-core",
)

/** Prefixes of plan ids: your plans ("meu-…") and any other at-home plan ("casa-…"). */
private val PLAN_PREFIXES = listOf("meu-" to "my-", "casa-" to "home-")

/** Fasting off ("livre"): a day choice's mode, and the middle part of a meal's "eaten" key. */
private const val OLD_FREE_MODE = "livre"

fun englishMindId(id: String): String = MIND_IDS[id] ?: id

fun englishPlanId(id: String): String {
    PLAN_IDS[id]?.let { return it }
    val (old, new) = PLAN_PREFIXES.firstOrNull { id.startsWith(it.first) } ?: return id
    return new + id.removePrefix(old)
}

fun englishFastingMode(mode: String): String = if (mode == OLD_FREE_MODE) FREE_MODE else mode

/** A meal's "eaten" key, `<date>|livre|<index>|<recipe>` before, `<date>|free|…` now. */
fun englishEatenKey(key: String): String = key.replace("|$OLD_FREE_MODE|", "|$FREE_MODE|")

fun MindFile.inEnglish(): MindFile = copy(
    attempts = attempts.map { it.copy(exercise = englishMindId(it.exercise)) },
    games = games.mapKeys { englishMindId(it.key) },
    notes = notes.map { it.copy(kind = englishMindId(it.kind)) },
)

fun ListsFile.inEnglish(): ListsFile = copy(
    lists = lists.map { list ->
        list.copy(
            kind = list.kind?.let { LIST_KINDS[it] ?: it },
            addAs = list.addAs?.let { LIST_STATES[it] ?: it },
            sort = list.sort?.let { LIST_SORTS[it] ?: it },
        )
    },
    items = items.map { item ->
        item.copy(
            status = item.status?.let { LIST_STATES[it] ?: it },
            record = item.record?.let { it.copy(source = LIST_SOURCES[it.source] ?: it.source) },
        )
    },
)

fun TasksFile.inEnglish(): TasksFile = copy(
    tasks = tasks.map { task ->
        task.copy(
            repeat = task.repeat?.let { TASK_REPEATS[it] ?: it },
            priority = task.priority?.let { TASK_PRIORITIES[it] ?: it },
        )
    },
)

fun WorkoutSession.inEnglish(): WorkoutSession {
    val id = englishPlanId(planId)
    val (name, named) = englishWorkoutNames(id, planName, exercises)
    return copy(planId = id, planName = name, exercises = named)
}

fun ActivePlan.inEnglish(): ActivePlan = copy(planId = englishPlanId(planId))

fun CustomPlan.inEnglish(): CustomPlan = copy(id = englishPlanId(id), days = days.map { it.inEnglish() })

fun DayChoice.inEnglish(): DayChoice = copy(mode = englishFastingMode(mode))

/**
 * Workout's part of a backup, with the ids of an older version renamed. Field names are read by
 * [WorkoutBackup] itself; each other module's field is renamed by its own
 * [com.myself.app.settings.BackupSection].
 */
fun WorkoutBackup.inEnglish(): WorkoutBackup = copy(
    workouts = workouts.map { it.inEnglish() },
    activePlan = activePlan?.inEnglish(),
    customPlans = customPlans?.map { it.inEnglish() },
)

// ---------------------------------------------------------------- Field names

/** Backup fields as an older version named them. [BackupFile] reads them through `@JsonNames`. */
object LegacyBackupFields {
    const val WORKOUTS = "treinos"
    const val MIND = "mente"
    const val NETWORK = "rede"
    const val TASKS = "tarefas"
    const val LISTS = "listas"
    val ALL = setOf(WORKOUTS, MIND, NETWORK, TASKS, LISTS)
}

/** Fields of a list and of an item as an older version named them, in saved lists and backups. */
object LegacyListFields {
    const val KIND = "modelo"
    const val RECORD = "ficha"
}

// ---------------------------------------------------------------- Preferences

private val REMINDER_FLAGS = mapOf("mente" to "mind", "bemestar" to "wellbeing")
private val REMINDER_TIMES = mapOf(
    "menteHour" to "mindHour",
    "menteMinute" to "mindMinute",
    "bemestarHour" to "wellbeingHour",
    "bemestarMinute" to "wellbeingMinute",
)

/** The reminder keys of Mind and Wellbeing. A value already under the new key wins. */
fun migrateReminderPrefs(prefs: Prefs) {
    val flags = REMINDER_FLAGS.filterKeys { prefs.contains(it) }
    val times = REMINDER_TIMES.filterKeys { prefs.contains(it) }
    if (flags.isEmpty() && times.isEmpty()) return
    val editor = prefs.edit()
    flags.forEach { (old, new) ->
        if (!prefs.contains(new)) editor.putBoolean(new, prefs.getBoolean(old, false))
        editor.remove(old)
    }
    times.forEach { (old, new) ->
        if (!prefs.contains(new)) editor.putInt(new, prefs.getInt(old, 0))
        editor.remove(old)
    }
    editor.commit()
}

private val nutriJson = Json { ignoreUnknownKeys = true }

/** Meals ticked off on a day without fasting, and day choices, saved with "livre". */
fun migrateNutriPrefs(prefs: Prefs, eatenKey: String, choicesKey: String) {
    val eaten = prefs.getStringSet(eatenKey, null).orEmpty()
    val raw = prefs.getString(choicesKey, null)
    val oldEaten = eaten.any { "|$OLD_FREE_MODE|" in it }
    val oldChoices = raw != null && "\"$OLD_FREE_MODE\"" in raw
    if (!oldEaten && !oldChoices) return
    val editor = prefs.edit()
    if (oldEaten) editor.putStringSet(eatenKey, eaten.map(::englishEatenKey).toSet())
    if (oldChoices) {
        runCatching { nutriJson.decodeFromString<Map<String, DayChoice>>(raw.orEmpty()) }.getOrNull()?.let { choices ->
            editor.putString(choicesKey, nutriJson.encodeToString(choices.mapValues { it.value.inEnglish() }))
        }
    }
    editor.commit()
}

/** The TMDB key moved from the "listas" preferences file to [file]. */
fun migrateListsPrefs(context: PlatformContext, file: String, key: String) {
    moveString(context.preferences("listas"), context.preferences(file), key, key)
}

/** The games' sound switch moved from "mente_jogos"/"som" to [file]/[key]. */
fun migrateGamesPrefs(context: PlatformContext, file: String, key: String) {
    val old = context.preferences("mente_jogos")
    if (!old.contains("som")) return
    val new = context.preferences(file)
    if (!new.contains(key)) new.edit().putBoolean(key, old.getBoolean("som", true)).commit()
    old.edit().remove("som").commit()
}

private fun moveString(old: Prefs, new: Prefs, oldKey: String, newKey: String) {
    if (!old.contains(oldKey)) return
    if (!new.contains(newKey)) new.edit().putString(newKey, old.getString(oldKey, null)).commit()
    old.edit().remove(oldKey).commit()
}

// ---------------------------------------------------------------- Notifications

/** Notification channels that were renamed: deleted once the new ones exist. */
val LEGACY_CHANNEL_IDS = listOf("myself_treino", "myself_nutricao", "myself_jejum", "myself_sono", "myself_mente")

/** Alarm actions of the Mind and Wellbeing reminders, scheduled by an older version: action → request code. */
val LEGACY_ALARM_ACTIONS = mapOf("com.myself.app.MENTE" to 22, "com.myself.app.BEMESTAR" to 23)

// ---------------------------------------------------------------- NAS

/** One of the app's folders on the NAS: its old name, its new one and how the files in it were renamed. */
data class NasFolderRename(val old: String, val new: String, val filePrefixes: Map<String, String>) {
    /** The new name of [file] in this folder, or null when it keeps its name. */
    fun newFileName(file: String): String? =
        filePrefixes.entries.firstOrNull { file.startsWith(it.key) }?.let { it.value + file.removePrefix(it.key) }
}

// Each module names its own in its [com.myself.app.modules.ModuleNas.renames].

/** Workout's folder and sessions, by their old names. */
internal val WORKOUT_NAS_RENAME = NasFolderRename("Treinos", WORKOUT_FOLDER, mapOf(OLD_WORKOUT_FILE_PREFIX to WORKOUT_FILE_PREFIX))

/** Mind's folder and days, by their old names. */
internal val MIND_NAS_RENAME = NasFolderRename("Mente", MIND_FOLDER, mapOf("mente_" to "mind_"))

/** Nutrition's folder and plan, by their old names. */
internal val NUTRI_NAS_RENAME = NasFolderRename("Nutricao", NUTRI_FOLDER, mapOf("plano_nutricao.json" to NUTRI_FILE))
