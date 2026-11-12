package com.myself.app.treino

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

@Serializable
data class TreinoSession(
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
    val planId: String = "corpo-12",
    val planName: String = "Corpo inteiro 12 semanas",
) {
    fun fileName(): String = "treino_${date}_${day}.json"
}

private val sessionJson = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = true
}

fun TreinoSession.encode(): String = sessionJson.encodeToString(this)

fun decodeTreinoSession(text: String): TreinoSession = sessionJson.decodeFromString(text)

fun blankSession(
    date: LocalDate,
    week: Int,
    dayId: String,
    light: Boolean,
    program: TrainingProgram = programById(GYM_PLAN_ID),
): TreinoSession {
    val day = program.days.first { it.id == dayId }
    return TreinoSession(
        date = date.toString(),
        week = week,
        day = dayId,
        light = light,
        planId = program.id,
        planName = program.name,
        exercises = day.exercisesAt(program.stageFor(week)).map { exercise ->
            val rx = prescriptionFor(program, week, exercise, light)
            // At home there is no load to type in: reps start at the bottom of the range.
            val reps = if (program.home && !exercise.timed) lowReps(rx.reps) else null
            LoggedExercise(
                id = exercise.id,
                name = exercise.pt,
                datasetName = exercise.name,
                substitute = false,
                sets = List(rx.sets) { LoggedSet(reps = reps) },
            )
        },
    )
}

/** Bottom of a rep range: "8–12" → 8, "10/lado" → 10, "8–12 por perna" → 8. Null for timed work. */
fun lowReps(reps: String): Int? {
    if (reps.contains("min") || timedWork(reps) != null) return null
    return Regex("\\d+").find(reps)?.value?.toInt()
}

/** Last completed kg/reps for this dataset id, newest session first. */
fun lastLoads(history: List<TreinoSession>, exerciseId: String): List<LoggedSet> {
    val newest = history.sortedByDescending { it.date }
    for (session in newest) {
        val match = session.exercises.firstOrNull { it.id == exerciseId && it.sets.any { set -> set.kg != null || set.reps != null } }
        if (match != null) return match.sets
    }
    return emptyList()
}

fun topWeight(history: List<TreinoSession>, exerciseId: String): List<Pair<String, Double>> {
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
