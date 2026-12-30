package com.myselfmanager.wear.workout

import com.myselfmanager.app.wearlink.WearDay
import com.myselfmanager.app.wearlink.WearExercise
import com.myselfmanager.app.wearlink.WearLogged
import com.myselfmanager.app.wearlink.WearPlan
import com.myselfmanager.app.wearlink.WearSession
import com.myselfmanager.app.wearlink.WearSet
import kotlinx.serialization.Serializable
import kotlin.math.max

/*
 * A workout on the watch: plain data and functions, no Android, so the tests drive it with their
 * own clock. Times are wall-clock milliseconds, so a workout saved to a file survives the process.
 */

/** One exercise being done: the plan's dose and the sets as logged so far. */
@Serializable
data class WorkoutExercise(
    val info: WearExercise,
    val sets: List<WearSet>,
    /** Left out of this workout: its sets still to do stay undone and no longer count. */
    val cancelled: Boolean = false,
) {
    /** The next set to do, or null when every set is done. */
    val nextSet: Int? get() = sets.indexOfFirst { !it.done }.takeIf { it >= 0 }

    val done: Boolean get() = sets.isNotEmpty() && sets.all { it.done }

    val timed: Boolean get() = info.timedSeconds != null
}

/** The rest after a set. */
@Serializable
data class Rest(val endsAt: Long, val total: Int)

/**
 * A timed set counting down ("30 s", "30 s per side"). While paused, [endsAt] is ignored and
 * [pausedLeft] holds the seconds still to go.
 */
@Serializable
data class WorkTimer(
    val exercise: Int,
    val set: Int,
    val endsAt: Long,
    val total: Int,
    val sides: Int = 1,
    val pausedLeft: Int? = null,
)

/** Where the last completed set is, for "Undo last set". */
@Serializable
data class SetRef(val exercise: Int, val set: Int)

@Serializable
data class Workout(
    /** Lisbon day it was started. */
    val date: String,
    val dayId: String,
    val dayLabel: String,
    val planId: String,
    val planName: String,
    val week: Int,
    val startedAt: String,
    val exercises: List<WorkoutExercise>,
    /** The exercise in focus. */
    val current: Int = 0,
    val rest: Rest? = null,
    val timer: WorkTimer? = null,
    val lastDone: SetRef? = null,
) {
    val exercise: WorkoutExercise? get() = exercises.getOrNull(current)

    val openSets: Int get() = exercises.filterNot { it.cancelled }.sumOf { exercise -> exercise.sets.count { !it.done } }

    val doneSets: Int get() = exercises.sumOf { exercise -> exercise.sets.count { it.done } }

    val allDone: Boolean get() = openSets == 0
}

/**
 * Starts [day] of [plan]. The sets come filled from last time, as the phone sent them; a workout
 * of the same day finished on the watch after that copy (still on its way to the phone) is newer,
 * so its kg and reps win.
 */
fun startWorkout(
    plan: WearPlan,
    day: WearDay,
    date: String,
    startedAt: String,
    recent: List<WearSession> = emptyList(),
): Workout {
    val newer = recent
        .filter { it.planId == plan.planId && it.finishedAt > plan.generatedAt }
        .sortedByDescending { it.finishedAt }
    return Workout(
        date = date,
        dayId = day.id,
        dayLabel = day.label,
        planId = plan.planId.orEmpty(),
        planName = plan.planName,
        week = plan.week,
        startedAt = startedAt,
        exercises = day.exercises.map { info ->
            val seeded = info.sets.ifEmpty { listOf(WearSet()) }.map { WearSet(kg = it.kg, reps = it.reps) }
            val last = newer.firstNotNullOfOrNull { session ->
                session.exercises.firstOrNull { it.id == info.id && it.sets.any { set -> set.done } }
            }
            val sets = if (last == null || info.timed()) seeded else seeded.mapIndexed { index, set ->
                val previous = last.sets.getOrNull(index)?.takeIf { it.done } ?: return@mapIndexed set
                WearSet(kg = previous.kg ?: set.kg, reps = previous.reps ?: set.reps)
            }
            WorkoutExercise(info, sets)
        },
    )
}

private fun WearExercise.timed(): Boolean = timedSeconds != null

private fun Workout.editCurrent(block: (WorkoutExercise) -> WorkoutExercise): Workout {
    val exercise = exercise ?: return this
    return copy(exercises = exercises.toMutableList().also { it[current] = block(exercise) })
}

/**
 * Moves the load of the next set by [delta] kg (never below 0, 0 is "no load"). The sets after it
 * that are not done yet follow: straight sets share one load.
 */
fun Workout.adjustKg(delta: Double): Workout = editCurrent { exercise ->
    val next = exercise.nextSet ?: return@editCurrent exercise
    val now = exercise.sets[next].kg ?: 0.0
    val kg = max(0.0, now + delta).takeIf { it > 0.0 }
    exercise.copy(sets = exercise.sets.mapIndexed { index, set -> if (index >= next && !set.done) set.copy(kg = kg) else set })
}

/**
 * Moves the reps of the next set by [delta] (never below 0, 0 is "not counted"). As with the load,
 * the sets after it that are not done yet follow.
 */
fun Workout.adjustReps(delta: Int): Workout = editCurrent { exercise ->
    val next = exercise.nextSet ?: return@editCurrent exercise
    val now = exercise.sets[next].reps ?: 0
    val reps = max(0, now + delta).takeIf { it > 0 }
    exercise.copy(sets = exercise.sets.mapIndexed { index, set -> if (index >= next && !set.done) set.copy(reps = reps) else set })
}

/**
 * Ticks the next set of the exercise in focus. A timed set records its seconds. Then the rest
 * starts (when the plan gives one and something is left to do). The focus stays: you pick the
 * next exercise yourself, from the list.
 */
fun Workout.completeSet(now: Long): Workout {
    val exercise = exercise ?: return this
    val next = exercise.nextSet ?: return this
    val updated = exercise.copy(
        sets = exercise.sets.mapIndexed { index, set ->
            if (index == next) set.copy(done = true, seconds = exercise.info.timedSeconds ?: set.seconds) else set
        },
    )
    val done = copy(
        exercises = exercises.toMutableList().also { it[current] = updated },
        timer = null,
        lastDone = SetRef(current, next),
    )
    val restSeconds = exercise.info.restSeconds
    val rest = if (restSeconds != null && restSeconds > 0 && !done.allDone) Rest(now + restSeconds * 1000L, restSeconds) else null
    return done.copy(rest = rest)
}

/**
 * The exercise in focus is under way: a set of it done and others left, or its timed set counting.
 * The workout opens on it; otherwise on the list, to pick what to do.
 */
val Workout.underWay: Boolean
    get() {
        val exercise = exercise ?: return false
        if (exercise.cancelled || exercise.done) return false
        return exercise.sets.any { it.done } || timer?.exercise == current
    }

/** The exercise in focus is over: every set done, or left out. The workout goes back to the list. */
val Workout.focusOver: Boolean get() = exercise?.let { it.done || it.cancelled } == true

/**
 * Ticks exercise [index] from the list, as done: its sets left are ticked with the kg and reps
 * they show (a timed set with its seconds), and one left out comes back. No rest starts.
 */
fun Workout.checkExercise(index: Int): Workout {
    val exercise = exercises.getOrNull(index) ?: return this
    if (exercise.done && !exercise.cancelled) return this
    val ticked = exercise.copy(
        cancelled = false,
        sets = exercise.sets.map { set -> if (set.done) set else set.copy(done = true, seconds = exercise.info.timedSeconds ?: set.seconds) },
    )
    val workout = copy(
        exercises = exercises.toMutableList().also { it[index] = ticked },
        timer = timer?.takeIf { it.exercise != index },
        // "Undo last set" is for sets ticked one by one; this one is unticked from the list.
        lastDone = null,
    )
    return workout.copy(rest = workout.rest.takeUnless { workout.allDone })
}

/** Unticks exercise [index] from the list: every set of it goes back to not done. */
fun Workout.uncheckExercise(index: Int): Workout {
    val exercise = exercises.getOrNull(index) ?: return this
    if (exercise.sets.none { it.done }) return this
    val open = exercise.copy(sets = exercise.sets.map { it.copy(done = false, seconds = null) })
    return copy(
        exercises = exercises.toMutableList().also { it[index] = open },
        lastDone = lastDone?.takeIf { it.exercise != index },
    )
}

/** Unticks the last set ticked, puts the focus back on it and drops the rest it started. */
fun Workout.undoLast(): Workout {
    val ref = lastDone ?: return this
    val exercise = exercises.getOrNull(ref.exercise) ?: return copy(lastDone = null)
    val set = exercise.sets.getOrNull(ref.set) ?: return copy(lastDone = null)
    val restored = exercise.copy(
        sets = exercise.sets.toMutableList().also { it[ref.set] = set.copy(done = false, seconds = null) },
    )
    return copy(
        exercises = exercises.toMutableList().also { it[ref.exercise] = restored },
        current = ref.exercise,
        rest = null,
        timer = null,
        lastDone = null,
    )
}

/** The exercise in focus has a set done to take back ([undoSet]). */
val Workout.canUndoSet: Boolean get() = exercise?.sets?.any { it.done } == true

/**
 * Unticks the last set done of the exercise in focus, from its own screen: one set back each time,
 * as far as its first. The rest that set started goes, and a timed set counting stops.
 */
fun Workout.undoSet(): Workout {
    val exercise = exercise ?: return this
    val last = exercise.sets.indexOfLast { it.done }.takeIf { it >= 0 } ?: return this
    val restored = exercise.copy(
        sets = exercise.sets.toMutableList().also { it[last] = it[last].copy(done = false, seconds = null) },
    )
    return copy(
        exercises = exercises.toMutableList().also { it[current] = restored },
        rest = rest.takeUnless { lastDone == SetRef(current, last) },
        timer = timer?.takeIf { it.exercise != current },
        lastDone = lastDone?.takeIf { it.exercise != current },
    )
}

/**
 * Puts the focus on exercise [index]; one that was cancelled comes back. A timed set running
 * elsewhere stops; the rest keeps counting.
 */
fun Workout.focus(index: Int): Workout {
    if (index !in exercises.indices) return this
    val back = exercises[index].takeIf { it.cancelled }?.let { exercises.toMutableList().also { list -> list[index] = it.copy(cancelled = false) } }
    return copy(current = index, timer = timer?.takeIf { it.exercise == index }, exercises = back ?: exercises)
}

/**
 * Leaves the exercise in focus out of the workout: the sets it has done stay, the others stay
 * undone and stop counting. Picking it in the list ([focus]) brings it back.
 */
fun Workout.cancelExercise(): Workout {
    val exercise = exercise?.takeUnless { it.cancelled } ?: return this
    val left = copy(
        exercises = exercises.toMutableList().also { it[current] = exercise.copy(cancelled = true) },
        timer = timer?.takeIf { it.exercise != current },
    )
    return left.copy(rest = left.rest.takeUnless { left.allDone })
}

/** One more set for the exercise in focus, with the load and reps of its last set. */
fun Workout.addSet(): Workout = editCurrent { exercise ->
    val seed = exercise.sets.lastOrNull()
    exercise.copy(sets = exercise.sets + WearSet(kg = seed?.kg, reps = seed?.reps))
}

fun Workout.skipRest(): Workout = copy(rest = null)

/** Adds [seconds] to the rest (or takes them off, never below one second left). */
fun Workout.addRest(seconds: Int, now: Long): Workout {
    val rest = rest ?: return this
    val endsAt = max(now + 1000L, rest.endsAt + seconds * 1000L)
    return copy(rest = rest.copy(endsAt = endsAt, total = max(rest.total, ((endsAt - now + 999) / 1000).toInt())))
}

/** Whole seconds left until [endsAt], rounded up so 200 ms still reads 1 s. */
fun secondsLeft(endsAt: Long, now: Long): Int {
    val remaining = endsAt - now
    if (remaining <= 0) return 0
    return ((remaining + 999) / 1000).toInt()
}

fun Workout.restLeft(now: Long): Int? = rest?.let { secondsLeft(it.endsAt, now) }

/** Starts the countdown of the next set of the timed exercise in focus. The rest, if any, ends. */
fun Workout.startTimer(now: Long): Workout {
    val exercise = exercise ?: return this
    val seconds = exercise.info.timedSeconds ?: return this
    val next = exercise.nextSet ?: return this
    return copy(rest = null, timer = WorkTimer(current, next, now + seconds * 1000L, seconds, exercise.info.sides))
}

fun Workout.timerLeft(now: Long): Int? = timer?.let { it.pausedLeft ?: secondsLeft(it.endsAt, now) }

/** Pauses the running countdown, or resumes a paused one. */
fun Workout.toggleTimer(now: Long): Workout {
    val timer = timer ?: return this
    return if (timer.pausedLeft == null) {
        copy(timer = timer.copy(pausedLeft = secondsLeft(timer.endsAt, now)))
    } else {
        copy(timer = timer.copy(endsAt = now + timer.pausedLeft * 1000L, pausedLeft = null))
    }
}

fun Workout.stopTimer(): Workout = copy(timer = null)

/** True while something counts down: the watch keeps a clock running. */
val Workout.counting: Boolean get() = rest != null || (timer != null && timer.pausedLeft == null)

/**
 * Moves the clocks to [now]: a rest that ran out ends; a timed set that ran out is ticked, and its
 * rest counts from when it ended, however late the watch looks (the screen may have been off).
 */
fun Workout.tick(now: Long): Workout {
    var workout = this
    workout.rest?.let { if (now >= it.endsAt) workout = workout.copy(rest = null) }
    val timer = workout.timer
    if (timer != null && timer.pausedLeft == null && secondsLeft(timer.endsAt, now) <= 0) {
        workout = workout.focus(timer.exercise).completeSet(timer.endsAt).let { done ->
            // The rest it started may be over already.
            done.rest?.takeIf { now >= it.endsAt }?.let { done.copy(rest = null) } ?: done
        }
    }
    return workout
}

/** The workout as the phone saves it. */
fun Workout.toSession(finishedAt: String): WearSession = WearSession(
    date = date,
    day = dayId,
    planId = planId,
    planName = planName,
    week = week,
    startedAt = startedAt,
    finishedAt = finishedAt,
    exercises = exercises.map { WearLogged(it.info.id, it.info.name, it.info.datasetName, it.sets) },
)

/** Kilograms moved: kg × reps over the sets done. */
fun WearSession.volumeKg(): Double = exercises.sumOf { exercise ->
    exercise.sets.filter { it.done }.sumOf { (it.kg ?: 0.0) * (it.reps ?: 0) }
}

fun WearSession.doneSets(): Int = exercises.sumOf { exercise -> exercise.sets.count { it.done } }

/** "60", "62.5": as the phone writes loads. */
fun formatKg(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else value.toString()

/** "1:05", "0:30", "12:00". */
fun clockText(seconds: Int): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
