package com.myself.app.workout

import com.myself.app.migration.inEnglish
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LoggedSet(
    val kg: Double? = null,
    val reps: Int? = null,
    val done: Boolean = false,
    /**
     * Seconds of work in a timed set ("30 s"), both sides together. Left out of the JSON while
     * null, so sets with reps (every gym session) are written exactly as before.
     */
    @EncodeDefault(EncodeDefault.Mode.NEVER)
    val seconds: Int? = null,
)

@Serializable
data class LoggedExercise(
    val id: String,
    val name: String,
    val datasetName: String,
    /** True in sessions saved with the old exercise swap. Kept so those files still read the same. */
    val substitute: Boolean = false,
    val sets: List<LoggedSet> = emptyList(),
)

/** Workout files, on the phone and on the NAS: `workout_<date>_<day>.json`. */
const val WORKOUT_FILE_PREFIX = "workout_"

@Serializable
data class WorkoutSession(
    val date: String,
    val week: Int,
    val day: String,
    val light: Boolean = false,
    val walkInstead: Boolean = false,
    val startedAt: String? = null,
    val finishedAt: String? = null,
    val durationMinutes: Int? = null,
    val notes: String = "",
    val sleepHours: Double? = null,
    val hrvMs: Double? = null,
    val restingHr: Int? = null,
    val exercises: List<LoggedExercise> = emptyList(),
    val uploaded: Boolean = false,
    /** Files written before plans had ids were all the first 12-week plan; new sessions always name their plan. */
    val planId: String = FULL_BODY_PLAN_ID,
    val planName: String = "Full body 12 weeks",
) {
    fun fileName(): String = "$WORKOUT_FILE_PREFIX${date}_${day}.json"
}

private val sessionJson = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
}

fun WorkoutSession.encode(): String = sessionJson.encodeToString(this)

/** A saved workout; one saved by an older version names its plan the way the app does now. */
fun decodeWorkoutSession(text: String): WorkoutSession = sessionJson.decodeFromString<WorkoutSession>(text).inEnglish()

fun blankSession(
    date: LocalDate,
    week: Int,
    dayId: String,
    light: Boolean,
    program: TrainingProgram = programById(GYM_PLAN_ID),
): WorkoutSession {
    val day = program.days.first { it.id == dayId }
    return WorkoutSession(
        date = date.toString(),
        week = week,
        day = dayId,
        light = light,
        planId = program.id,
        planName = program.name,
        exercises = day.exercisesAt(program.stageFor(week)).map { exercise ->
            val rx = prescriptionFor(program, week, exercise, light)
            // Reps start at the bottom of the plan's range ("8–12" → 8); timed work has none.
            val reps = if (!exercise.timed) lowReps(rx.reps) else null
            LoggedExercise(
                id = exercise.id,
                name = exercise.title,
                datasetName = exercise.name,
                substitute = false,
                sets = List(rx.sets) { LoggedSet(reps = reps) },
            )
        },
    )
}

/**
 * A new session of [dayId] filled with your last loads: the kg of last time and, where the plan
 * counts reps, the reps too. A set with nothing from last time (one more set than then, or one
 * left blank) takes the set before it; the first set, the plan's starting reps. The phone's
 * Workout and the watch both start from it.
 */
fun prefilledSession(
    date: LocalDate,
    week: Int,
    dayId: String,
    light: Boolean,
    program: TrainingProgram,
    history: List<WorkoutSession>,
): WorkoutSession {
    val blank = blankSession(date, week, dayId, light, program)
    return blank.copy(
        exercises = blank.exercises.map { logged ->
            val prior = lastLoads(history, logged.id)
            // Timed sets carry no reps; a set with no earlier value keeps the plan's starting reps.
            val timed = planFor(program, dayId, logged, week)?.timed == true
            if (prior.isEmpty()) return@map logged
            val sets = mutableListOf<LoggedSet>()
            logged.sets.forEachIndexed { index, set ->
                val previous = prior.getOrNull(index)
                val before = sets.lastOrNull()
                sets += set.copy(
                    kg = previous?.kg ?: before?.kg,
                    reps = if (timed) null else previous?.reps ?: before?.reps ?: set.reps,
                )
            }
            logged.copy(sets = sets)
        },
    )
}

/**
 * The progression hint per exercise id (the load to try next), from the finished sessions in
 * [sessions] other than [session] itself.
 */
fun progressionHints(session: WorkoutSession, sessions: List<WorkoutSession>): Map<String, String> {
    val history = sessions.filter { it.finishedAt != null && !(it.date == session.date && it.day == session.day) }
    val program = programById(session.planId)
    if (program.days.none { it.id == session.day }) return emptyMap()
    return session.exercises.mapNotNull { logged ->
        val exercise = planFor(program, session.day, logged, session.week) ?: return@mapNotNull null
        val rx = prescriptionFor(program, session.week, exercise, session.light)
        val previous = lastLoads(history, logged.id)
        val hint = progressionHint(exercise, rx.reps, previous) ?: return@mapNotNull null
        logged.id to hint.message
    }.toMap()
}

/** Bottom of a rep range: "8–12" → 8, "10/side" → 10, "8–12 per leg" → 8. Null for timed work. */
fun lowReps(reps: String): Int? {
    if (reps.contains("min") || timedWork(reps) != null) return null
    return Regex("\\d+").find(reps)?.value?.toInt()
}

/** Last completed kg/reps for this dataset id, newest session first. */
fun lastLoads(history: List<WorkoutSession>, exerciseId: String): List<LoggedSet> {
    val newest = history.sortedByDescending { it.date }
    for (session in newest) {
        val match = session.exercises.firstOrNull { it.id == exerciseId && it.sets.any { set -> set.kg != null || set.reps != null } }
        if (match != null) return match.sets
    }
    return emptyList()
}

fun topWeight(history: List<WorkoutSession>, exerciseId: String): List<Pair<String, Double>> {
    return history
        .mapNotNull { session ->
            val kg = session.exercises
                .filter { it.id == exerciseId }
                .flatMap { it.sets }
                .mapNotNull { it.kg }
                .maxOrNull()
            kg?.let { session.date to it }
        }
        .sortedBy { it.first }
}
