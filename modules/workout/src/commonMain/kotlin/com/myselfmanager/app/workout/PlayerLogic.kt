package com.myselfmanager.app.workout

data class ExerciseCue(
    val gif: String?,
    val muscles: String,
    val steps: List<String>,
    val equip: String = "",
    /** Your own note for the exercise, in a plan of yours. */
    val note: String? = null,
)

/**
 * The plan exercise behind a logged one. With [week], that week's phase is searched first (the
 * same exercise can have another role in another phase); then every phase of the day, so a
 * session saved in an earlier phase still finds its exercise.
 *
 * An exercise's own id comes first: in a day with both the squat and the leg press, a logged leg
 * press is the leg press, even though the squat once offered it as its swap. Only a session saved
 * with the old swap ([LoggedExercise.substitute]) looks for the exercise it replaced first.
 */
fun planFor(program: TrainingProgram, dayId: String, logged: LoggedExercise, week: Int? = null): PlanExercise? {
    val day = program.days.firstOrNull { it.id == dayId } ?: return null
    val own: (PlanExercise) -> Boolean = { it.id == logged.id }
    val swap: (PlanExercise) -> Boolean = { it.substitute.id == logged.id }
    val order = if (logged.substitute) listOf(swap, own) else listOf(own, swap)
    val lists = listOfNotNull(week?.let { day.exercisesAt(program.stageFor(it)) }, day.allExercises())
    for (match in order) {
        for (list in lists) list.firstOrNull(match)?.let { return it }
    }
    return null
}

/**
 * The exercise behind a logged one in any saved session, also when its plan has left the
 * library, or is a plan of yours you since edited or deleted: the session's own plan and day
 * first, then any exercise the app knows by that id (the catalogue included).
 */
fun sessionExercise(session: WorkoutSession, logged: LoggedExercise): PlanExercise? {
    val program = findProgram(session.planId)
    return program?.let { planFor(it, session.day, logged, session.week) } ?: knownExercise(session, logged.id)
}

/** Animation, muscles and steps for a logged exercise of any saved session (see [sessionExercise]). */
fun sessionCue(session: WorkoutSession, logged: LoggedExercise): ExerciseCue {
    val program = findProgram(session.planId)
    if (program != null && planFor(program, session.day, logged) != null) return cueFor(program, session.day, logged)
    return knownExercise(session, logged.id)?.let(::cueOf) ?: ExerciseCue(null, "", emptyList())
}

/**
 * An exercise no longer in the session's plan. A session of a plan of yours looks in your plans and
 * the catalogue first (by catalogue id), so it reads as it did in the workout; any other session
 * keeps the library's own lookup.
 */
private fun knownExercise(session: WorkoutSession, id: String): PlanExercise? =
    if (session.planId.startsWith(CUSTOM_PLAN_PREFIX)) {
        CustomPlanRegistry.exercise(id) ?: Catalog.getBlocking()?.byId(id)?.toPlanExercise() ?: exerciseById(id)
    } else {
        exerciseById(id)
    }

/** Animation, muscles, equipment and every step of a plan exercise, for the read-only view. */
fun cueOf(exercise: PlanExercise): ExerciseCue = ExerciseCue(
    gif = exercise.gif.takeUnless { it.isBlank() },
    muscles = musclesOf(exercise),
    steps = exercise.steps,
    equip = exercise.equip,
    note = exercise.note?.takeIf { it.isNotBlank() },
)

/** The cue for [logged] done as [plan]. Done as its old swap: the substitute's animation and equipment. */
fun cueOf(plan: PlanExercise, logged: LoggedExercise): ExerciseCue {
    val legacySwap = logged.substitute || (logged.id != plan.id && logged.id == plan.substitute.id)
    val cue = cueOf(plan)
    return if (legacySwap) cue.copy(gif = plan.substitute.gif.takeUnless { it.isBlank() }, equip = plan.substitute.equip) else cue
}

fun cueFor(program: TrainingProgram, dayId: String, logged: LoggedExercise): ExerciseCue {
    val plan = planFor(program, dayId, logged) ?: return ExerciseCue(null, "", emptyList())
    return cueOf(plan, logged)
}

private fun musclesOf(exercise: PlanExercise): String = listOfNotNull(
    exercise.target.takeIf { it.isNotBlank() },
    exercise.secondary.takeIf { it.isNotBlank() },
).joinToString(" · ")

/** [effortText], or null when a plan of yours leaves the effort out. */
fun effortTextOrNull(rpe: String): String? = if (rpe.isBlank()) null else effortText(rpe)

/** "6–7" reads "Effort 6–7/10". */
fun effortText(rpe: String): String = "Effort ${rpe.trim()}/10"

fun toggleSetIn(session: WorkoutSession, exerciseIndex: Int, setIndex: Int): WorkoutSession {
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

/**
 * The tick of set [setIndex] completed exercise [exerciseIndex]: the set was open and now every set
 * is done. The workout then goes back to its list of exercises, to pick the next one.
 */
fun completedBy(before: WorkoutSession, after: WorkoutSession, exerciseIndex: Int, setIndex: Int): Boolean {
    val wasDone = before.exercises.getOrNull(exerciseIndex)?.sets?.getOrNull(setIndex)?.done == true
    val sets = after.exercises.getOrNull(exerciseIndex)?.sets.orEmpty()
    return !wasDone && sets.getOrNull(setIndex)?.done == true && sets.all { it.done }
}

/** Some sets of the exercise done, others left (and not left out): the workout reopens on it. */
fun exerciseUnderWay(exercise: LoggedExercise?): Boolean =
    exercise != null && !exercise.leftOut && exercise.sets.any { it.done } && exercise.sets.any { !it.done }

/** You are done with the exercise: every set done, or left out. */
fun exerciseOver(exercise: LoggedExercise): Boolean = exercise.leftOut || exerciseDone(exercise)

/** The next set to do of the exercise, or null when every set is done. */
fun nextSet(exercise: LoggedExercise): Int? = exercise.sets.indexOfFirst { !it.done }.takeIf { it >= 0 }

/** "Set 2 of 3": the next set to do, or the last one when every set is done. */
fun setLabel(exercise: LoggedExercise): String =
    "Set ${(nextSet(exercise) ?: exercise.sets.lastIndex) + 1} of ${exercise.sets.size}"

/** The last set done of exercise [exerciseIndex], which "Undo last set" takes back; null when none is. */
fun lastSetDone(session: WorkoutSession, exerciseIndex: Int): Int? =
    session.exercises.getOrNull(exerciseIndex)?.sets?.indexOfLast { it.done }?.takeIf { it >= 0 }

/**
 * "Undo last set": the last set done of exercise [exerciseIndex] back to not done, one set each time
 * as far as its first, as on the watch.
 */
fun withLastSetUndone(session: WorkoutSession, exerciseIndex: Int): WorkoutSession {
    val exercise = session.exercises.getOrNull(exerciseIndex) ?: return session
    val last = lastSetDone(session, exerciseIndex) ?: return session
    val sets = exercise.sets.toMutableList().also { it[last] = it[last].copy(done = false, seconds = null) }
    return session.copy(exercises = session.exercises.toMutableList().also { it[exerciseIndex] = exercise.copy(sets = sets) })
}

/** Exercise [exerciseIndex] left out of the workout ([leftOut] true), or brought back (false). */
fun withExerciseLeftOut(session: WorkoutSession, exerciseIndex: Int, leftOut: Boolean = true): WorkoutSession {
    val exercise = session.exercises.getOrNull(exerciseIndex) ?: return session
    if (exercise.leftOut == leftOut) return session
    return session.copy(exercises = session.exercises.toMutableList().also { it[exerciseIndex] = exercise.copy(leftOut = leftOut) })
}

/** Every set of the exercise done. */
fun exerciseDone(exercise: LoggedExercise): Boolean = exercise.sets.isNotEmpty() && exercise.sets.all { it.done }

/**
 * Set [setIndex]'s kg to [kg], and the sets after it not done yet follow: straight sets share one
 * load, as on the watch.
 */
fun withKgFrom(session: WorkoutSession, exerciseIndex: Int, setIndex: Int, kg: Double?): WorkoutSession =
    editSetsFrom(session, exerciseIndex, setIndex) { it.copy(kg = kg) }

/** Set [setIndex]'s reps to [reps], and the sets after it not done yet follow, as the kg do. */
fun withRepsFrom(session: WorkoutSession, exerciseIndex: Int, setIndex: Int, reps: Int?): WorkoutSession =
    editSetsFrom(session, exerciseIndex, setIndex) { it.copy(reps = reps) }

private fun editSetsFrom(session: WorkoutSession, exerciseIndex: Int, setIndex: Int, change: (LoggedSet) -> LoggedSet): WorkoutSession {
    val exercise = session.exercises.getOrNull(exerciseIndex) ?: return session
    if (setIndex !in exercise.sets.indices) return session
    val sets = exercise.sets.mapIndexed { index, set -> if (index == setIndex || (index > setIndex && !set.done)) change(set) else set }
    return session.copy(exercises = session.exercises.toMutableList().also { it[exerciseIndex] = exercise.copy(sets = sets) })
}

/**
 * Exercise [exerciseIndex] ticked whole, from the list: its sets left are done with the kg and reps
 * they show. A timed set records its [timedSeconds].
 */
fun withExerciseChecked(session: WorkoutSession, exerciseIndex: Int, timedSeconds: Int?): WorkoutSession {
    val exercise = session.exercises.getOrNull(exerciseIndex) ?: return session
    val sets = exercise.sets.map { set -> if (set.done) set else set.copy(done = true, seconds = timedSeconds ?: set.seconds) }
    // One left out comes back, done.
    return session.copy(exercises = session.exercises.toMutableList().also { it[exerciseIndex] = exercise.copy(sets = sets, leftOut = false) })
}

/** Exercise [exerciseIndex] unticked from the list: every set of it back to not done. */
fun withExerciseUnchecked(session: WorkoutSession, exerciseIndex: Int): WorkoutSession {
    val exercise = session.exercises.getOrNull(exerciseIndex) ?: return session
    val sets = exercise.sets.map { it.copy(done = false, seconds = null) }
    return session.copy(exercises = session.exercises.toMutableList().also { it[exerciseIndex] = exercise.copy(sets = sets) })
}

/** A session you left with the back button, still open to resume. */
fun canResume(session: WorkoutSession): Boolean =
    session.finishedAt == null && !session.startedAt.isNullOrBlank()

/** Only a finished workout counts. A cancelled one must not. */
fun workoutCounts(session: WorkoutSession): Boolean = session.finishedAt != null

data class FinishOutcome(val title: String, val body: String, val banner: String)

/** What the person sees after Finish. Without a server the workout is simply kept on the phone, no error. */
fun finishOutcome(serverReady: Boolean, sent: Int?, error: String?): FinishOutcome = when {
    !serverReady -> FinishOutcome("Workout saved", "It stays on this phone.", "Workout saved on this phone.")
    sent != null && sent > 0 -> FinishOutcome("Workout saved to the server", "It went up.", "Workout saved to the server.")
    error != null -> FinishOutcome(
        "Workout kept on the phone",
        "The server didn't answer. It goes up with the next sync.",
        "Saved on the phone. The server didn't answer ($error).",
    )
    else -> FinishOutcome(
        "Workout kept on the phone",
        "It goes up with the next sync.",
        "Saved on the phone. It goes up with the next sync.",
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

/**
 * A timed set counting down: [left] of [total] seconds for set [set] of exercise [exercise].
 * A "per side" set ([sides] = 2) works the first side for the first half and the second after.
 */
data class WorkTimer(
    val exercise: Int,
    val set: Int,
    val left: Int,
    val total: Int,
    val sides: Int = 1,
    val paused: Boolean = false,
) {
    /** Side being worked, 1 or 2. */
    val side: Int get() = if (sides < 2 || left > total / 2) 1 else 2

    /** Seconds left on the side being worked. */
    val sideLeft: Int get() = if (sides < 2 || side == 2) left else left - total / 2

    /** Share of the set already done, 0 to 1. */
    val progress: Float get() = if (total <= 0) 1f else (total - left).toFloat() / total
}

/** Sets not yet ticked across the whole session; those of an exercise left out no longer count. */
fun openSets(session: WorkoutSession): Int =
    session.exercises.filterNot { it.leftOut }.sumOf { exercise -> exercise.sets.count { !it.done } }

/** Reps and seconds done in a home session, and the best set per exercise compared with earlier sessions. */
data class HomeRecap(val reps: Int, val seconds: Int, val records: List<String>)

/**
 * The summary for a plan without loads: total reps, total timed seconds, and a record when an
 * exercise's best set has more reps than in any earlier session.
 */
fun homeRecap(session: WorkoutSession, earlier: List<WorkoutSession>): HomeRecap {
    val done = session.exercises.flatMap { exercise -> exercise.sets.filter { it.done } }
    val records = session.exercises.mapNotNull { exercise ->
        val best = exercise.sets.filter { it.done && it.seconds == null }.mapNotNull { it.reps }.maxOrNull() ?: return@mapNotNull null
        val previous = earlier.flatMap { it.exercises }.filter { it.id == exercise.id }
            .flatMap { it.sets }.filter { it.done && it.seconds == null }.mapNotNull { it.reps }.maxOrNull() ?: return@mapNotNull null
        if (best > previous) "${exercise.name} · ${if (best == 1) "1 rep" else "$best reps"}" to best.toDouble() / previous else null
    }.sortedByDescending { it.second }.map { it.first }
    return HomeRecap(
        reps = done.filter { it.seconds == null }.sumOf { it.reps ?: 0 },
        seconds = done.sumOf { it.seconds ?: 0 },
        records = records,
    )
}

fun withExtraSet(session: WorkoutSession, exerciseIndex: Int): WorkoutSession {
    val exercises = session.exercises.toMutableList()
    val exercise = exercises.getOrNull(exerciseIndex) ?: return session
    val seed = exercise.sets.lastOrNull()
    exercises[exerciseIndex] = exercise.copy(
        sets = exercise.sets + LoggedSet(kg = seed?.kg, reps = seed?.reps, done = false),
    )
    return session.copy(exercises = exercises)
}
