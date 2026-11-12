package com.myself.app.treino

data class ExerciseCue(
    val gif: String?,
    val muscles: String,
    val steps: List<String>,
    val equip: String = "",
)

/** The plan exercise behind a logged one. Sessions saved with an old swap carry the substitute's id. */
fun planFor(program: TrainingProgram, dayId: String, logged: LoggedExercise): PlanExercise? =
    program.days.firstOrNull { it.id == dayId }?.exercises
        ?.firstOrNull { it.id == logged.id || it.substitute.id == logged.id }

/** Animation, muscles, equipment and every step of a plan exercise, for the read-only view. */
fun cueOf(exercise: PlanExercise): ExerciseCue = ExerciseCue(
    gif = exercise.gif.takeUnless { it.isBlank() },
    muscles = musclesOf(exercise),
    steps = exercise.steps,
    equip = exercise.equip,
)

fun cueFor(program: TrainingProgram, dayId: String, logged: LoggedExercise): ExerciseCue {
    val plan = planFor(program, dayId, logged) ?: return ExerciseCue(null, "", emptyList())
    val legacySwap = logged.substitute || logged.id == plan.substitute.id
    return if (legacySwap) {
        cueOf(plan).copy(gif = plan.substitute.gif.takeUnless { it.isBlank() }, equip = plan.substitute.equip)
    } else {
        cueOf(plan)
    }
}

private fun musclesOf(exercise: PlanExercise): String = listOfNotNull(
    exercise.target.takeIf { it.isNotBlank() },
    exercise.secondary.takeIf { it.isNotBlank() },
).joinToString(" · ")

/** "6–7" reads "Esforço 6–7/10". The light day's "6–7 (−1)" is one point lower: "Esforço 5–6/10". */
fun effortText(rpe: String): String {
    val base = rpe.substringBefore(" (").trim()
    val value = if (rpe.contains("(−1)")) {
        Regex("\\d+").replace(base) { match -> (match.value.toInt() - 1).coerceAtLeast(1).toString() }
    } else {
        base
    }
    return "Esforço $value/10"
}

fun toggleSetIn(session: TreinoSession, exerciseIndex: Int, setIndex: Int): TreinoSession {
    val exercises = session.exercises.toMutableList()
    val exercise = exercises.getOrNull(exerciseIndex) ?: return session
    if (setIndex !in exercise.sets.indices) return session
    exercises[exerciseIndex] = exercise.copy(
        sets = exercise.sets.mapIndexed { index, set ->
            if (index == setIndex) set.copy(done = !set.done) else set
        },
    )
    return session.copy(exercises = exercises)
}

/** When the focused exercise's last open set is ticked, move to the next exercise. */
fun focusAfterToggle(
    before: TreinoSession,
    after: TreinoSession,
    exerciseIndex: Int,
    setIndex: Int,
    focus: Int,
): Int {
    val wasDone = before.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
    val nowDone = after.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
    if (wasDone || !nowDone) return focus
    val sets = after.exercises.getOrNull(exerciseIndex)?.sets.orEmpty()
    if (sets.isNotEmpty() && sets.all { it.done }) {
        val next = exerciseIndex + 1
        if (next < after.exercises.size) return next
    }
    return focus
}

/** A session you left with the back button, still open to resume. */
fun canResume(session: TreinoSession): Boolean =
    session.finishedAt == null && !session.startedAt.isNullOrBlank()

/** Only a finished workout counts. A cancelled one must not. */
fun workoutCounts(session: TreinoSession): Boolean = session.finishedAt != null

data class FinishOutcome(val title: String, val body: String, val banner: String)

/** What the person sees after Terminar. Without a NAS the workout is simply kept on the phone, no error. */
fun finishOutcome(nasReady: Boolean, sent: Int?, error: String?): FinishOutcome = when {
    !nasReady -> FinishOutcome("Treino guardado", "Fica neste telemóvel.", "Treino guardado neste telemóvel.")
    sent != null && sent > 0 -> FinishOutcome("Treino guardado no NAS", "O ficheiro foi enviado.", "Treino guardado no NAS.")
    error != null -> FinishOutcome(
        "Treino ficou no telemóvel",
        "O NAS não respondeu. Tenta de novo em Definições.",
        "Guardado no telemóvel. O NAS não respondeu ($error).",
    )
    else -> FinishOutcome(
        "Treino ficou no telemóvel",
        "O NAS não aceitou o envio.",
        "Guardado no telemóvel. O NAS não aceitou o envio.",
    )
}

/**
 * Whole seconds of rest left until [endsAtMillis], rounded up so 200 ms still reads 1 s.
 * Both clocks must count deep sleep (elapsedRealtime), so the screen-off time is not lost.
 */
fun restSecondsLeft(endsAtMillis: Long, nowMillis: Long): Int {
    val remaining = endsAtMillis - nowMillis
    if (remaining <= 0) return 0
    return ((remaining + 999) / 1000).toInt()
}

/** Sets not yet ticked across the whole session. */
fun openSets(session: TreinoSession): Int = session.exercises.sumOf { exercise -> exercise.sets.count { !it.done } }

fun withExtraSet(session: TreinoSession, exerciseIndex: Int): TreinoSession {
    val exercises = session.exercises.toMutableList()
    val exercise = exercises.getOrNull(exerciseIndex) ?: return session
    val seed = exercise.sets.lastOrNull()
    exercises[exerciseIndex] = exercise.copy(
        sets = exercise.sets + LoggedSet(kg = seed?.kg, reps = seed?.reps, done = false),
    )
    return session.copy(exercises = exercises)
}
