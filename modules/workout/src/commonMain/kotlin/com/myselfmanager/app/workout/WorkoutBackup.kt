package com.myselfmanager.app.workout

import com.myselfmanager.app.migration.LegacyBackupFields
import com.myselfmanager.app.migration.inEnglish
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.settings.counted
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNames
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.jsonObject
import okio.Path

/**
 * Workout's part of the backup: the sessions, your plans and the active plan. They are the file's
 * own `workouts`, `activePlan` and `customPlans` fields, as in the first backups.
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
    /** The file says nothing of an active plan (not even that there is none): the phone keeps its own. */
    val planMissing: Boolean = false,
)

/** Reads whether `activePlan` is in the file at all, which a null can't tell. */
private object WorkoutBackupSerializer : JsonTransformingSerializer<WorkoutBackup>(WorkoutBackup.serializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if ("activePlan" in element.jsonObject) element else JsonObject(element.jsonObject + ("planMissing" to JsonPrimitive(true)))
}

val WorkoutBackupSection = BackupSection(
    key = "workouts",
    serializer = WorkoutBackupSerializer,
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
 * yours is known when it is read back. What the file doesn't have stays as it is on the phone; a
 * copy made with no plan says so (`"activePlan": null`), and leaves none here either.
 */
internal fun restoreWorkout(root: Path, backup: WorkoutBackup) {
    backup.customPlans?.let { CustomPlanStore(root).replaceAll(it) }
    val workouts = WorkoutStore(root)
    backup.workouts?.let(workouts::replaceAll)
    if (!backup.planMissing) workouts.writeActive(backup.activePlan)
}
