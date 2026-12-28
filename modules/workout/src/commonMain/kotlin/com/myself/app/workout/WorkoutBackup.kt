package com.myself.app.workout

import com.myself.app.migration.LegacyBackupFields
import com.myself.app.migration.inEnglish
import com.myself.app.platform.filesPath
import com.myself.app.settings.BACKUP_VERSION
import com.myself.app.settings.BackupSection
import com.myself.app.settings.counted
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames
import okio.Path

/**
 * Workout's part of the backup: the sessions, your plans and the active plan. They are the file's
 * own `workouts`, `activePlan` and `customPlans` fields, as in the first backups. [version] is the
 * file's, read from it: a version 1 file never had a plan.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WorkoutBackup(
    @JsonNames(LegacyBackupFields.WORKOUTS)
    /** Null in a file without them (one made by hand): the phone keeps its own. */
    val workouts: List<WorkoutSession>? = null,
    val activePlan: ActivePlan? = null,
    /** Your plans, deleted ones kept for their sessions included. Null in files from before "Create my plan". */
    val customPlans: List<CustomPlan>? = null,
    val version: Int = BACKUP_VERSION,
)

val WorkoutBackupSection = BackupSection(
    key = "workouts",
    serializer = WorkoutBackup.serializer(),
    oldKeys = setOf(LegacyBackupFields.WORKOUTS),
    alsoKeys = setOf("activePlan", "customPlans"),
    read = { context ->
        val store = WorkoutStore(context.filesPath)
        WorkoutBackup(store.list(), store.readActive(), CustomPlanStore(context.filesPath).all())
    },
    write = { context, backup -> restoreWorkout(context.filesPath, backup) },
    upgrade = { it.inEnglish() },
    describe = { backup ->
        val plans = backup.customPlans.orEmpty().count { !it.deleted }
        listOfNotNull(
            backup.workouts?.let { counted(it.size, "workout", "workouts") },
            if (plans > 0) counted(plans, "plan of yours", "plans of yours") else null,
        ).joinToString(", ").ifEmpty { null }
    },
)

/**
 * Sessions, your plans and the active plan from a backup. The plans go first, so an active plan of
 * yours is known when it is read back. A file without `customPlans` or without `workouts` leaves the
 * phone's alone, and one without `workouts` its active plan too. A copy made with no plan (version 2,
 * no `activePlan`) leaves no plan here either; a version 1 file never had one, so the phone keeps its
 * own.
 */
internal fun restoreWorkout(root: Path, backup: WorkoutBackup) {
    backup.customPlans?.let { CustomPlanStore(root).replaceAll(it) }
    val workouts = WorkoutStore(root)
    backup.workouts?.let(workouts::replaceAll)
    when {
        backup.activePlan != null -> workouts.writeActive(backup.activePlan)
        backup.workouts != null && backup.version >= 2 -> workouts.writeActive(null)
    }
}
