package com.myself.app.migration

import com.myself.app.platform.Prefs
import com.myself.app.platform.delete
import com.myself.app.platform.exists
import com.myself.app.platform.fileSystem
import com.myself.app.platform.isDirectory
import com.myself.app.platform.listFiles
import com.myself.app.platform.mkdirs
import com.myself.app.platform.renameTo
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import okio.FileSystem
import okio.Path

/*
 * The names this app saved in Portuguese until December 2026, and the English names it uses now.
 *
 * Files and folders on the phone, preference keys, ids inside saved data, backups and the app's
 * folders on the NAS that still carry an old name are moved or read through here, so data from an
 * older version keeps working. The names inside one module's data (its ids, its preferences, its
 * folder on the NAS) are in that module's own Legacy<Module>Names.kt, in this same package. Once
 * no phone, backup or NAS folder has them any more, these files and their callers can go.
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
const val OLD_WORKOUT_FILE_PREFIX = "treino_"

/** What workout files start with now (Workout's `WORKOUT_FILE_PREFIX`). */
private const val NEW_WORKOUT_FILE_PREFIX = "workout_"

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
        runCatching { renamePrefixed(root / "workouts", OLD_WORKOUT_FILE_PREFIX, NEW_WORKOUT_FILE_PREFIX) }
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

// Each module's own rename is in its Legacy<Module>Names.kt, given in its
// [com.myself.app.modules.ModuleNas.renames].
