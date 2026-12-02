package com.myself.app.migration

import com.myself.app.workout.ActivePlan
import com.myself.app.workout.CustomPlan
import com.myself.app.workout.WORKOUT_FILE_PREFIX
import com.myself.app.workout.WORKOUT_FOLDER
import com.myself.app.workout.WorkoutBackup
import com.myself.app.workout.WorkoutSession

/*
 * Workout's names as an older version saved them, in Portuguese until December 2026: the plans'
 * ids in workouts, the active plan, your plans and backups, and Workout's folder and sessions on
 * the NAS. The texts inside plans and workouts are in LegacyPlanTexts.kt; the names the whole app
 * shares are in core's LegacyNames.kt.
 */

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

fun englishPlanId(id: String): String {
    PLAN_IDS[id]?.let { return it }
    val (old, new) = PLAN_PREFIXES.firstOrNull { id.startsWith(it.first) } ?: return id
    return new + id.removePrefix(old)
}

fun WorkoutSession.inEnglish(): WorkoutSession {
    val id = englishPlanId(planId)
    val (name, named) = englishWorkoutNames(id, planName, exercises)
    return copy(planId = id, planName = name, exercises = named)
}

fun ActivePlan.inEnglish(): ActivePlan = copy(planId = englishPlanId(planId))

fun CustomPlan.inEnglish(): CustomPlan = copy(id = englishPlanId(id), days = days.map { it.inEnglish() })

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

/** Workout's folder and sessions, by their old names. */
internal val WORKOUT_NAS_RENAME = NasFolderRename("Treinos", WORKOUT_FOLDER, mapOf(OLD_WORKOUT_FILE_PREFIX to WORKOUT_FILE_PREFIX))
