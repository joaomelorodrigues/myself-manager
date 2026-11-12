package com.myself.app.treino

data class ExerciseCue(
    val gif: String?,
    val muscles: String,
    val steps: List<String>,
)

fun cueFor(program: TrainingProgram, dayId: String, logged: LoggedExercise): ExerciseCue {
    val plan = program.days.firstOrNull { it.id == dayId }?.exercises
        ?.firstOrNull { it.id == logged.id || it.substitute.id == logged.id }
    val gif = when {
        plan == null -> null
        logged.substitute || logged.id == plan.substitute.id -> plan.substitute.gif
        else -> plan.gif
    }.takeUnless { it.isNullOrBlank() }
    val muscles = listOfNotNull(
        plan?.target?.takeIf { it.isNotBlank() },
        plan?.secondary?.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    return ExerciseCue(gif, muscles, plan?.steps.orEmpty().take(3))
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

fun withExtraSet(session: TreinoSession, exerciseIndex: Int): TreinoSession {
    val exercises = session.exercises.toMutableList()
    val exercise = exercises.getOrNull(exerciseIndex) ?: return session
    val seed = exercise.sets.lastOrNull()
    exercises[exerciseIndex] = exercise.copy(
        sets = exercise.sets + LoggedSet(kg = seed?.kg, reps = seed?.reps, done = false),
    )
    return session.copy(exercises = exercises)
}
