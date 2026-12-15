package com.myself.app.workout

import com.myself.app.platform.pad2
import kotlin.math.roundToInt

/*
 * How long an exercise and a whole session take, from what the plan prescribes.
 *
 * Each set is its reps at a controlled ~4 s each plus ~15 s to get into position, then
 * the prescribed rest. The rest after the last set counts too: it is the walk to the next
 * station. A timed set ("40 s", "30 s per side", "5 min") counts its seconds on each side plus
 * ~5 s to get into position, then the rest. Ranges use their middle.
 */

const val SECONDS_PER_REP = 4
const val SET_SETUP_SECONDS = 15
const val TIMED_SET_SETUP_SECONDS = 5

/** One set against the clock: [seconds] of work on each of [sides] (2 for "per side" and "per leg"). */
data class TimedWork(val seconds: Int, val sides: Int) {
    val total: Int get() = seconds * sides
}

private val TIMED_SET = Regex("^\\s*(\\d+)(?:\\s*[–-]\\s*(\\d+))?\\s*s(?:\\s|$)")
private val TIMED_MINUTES = Regex("^\\s*(\\d+)(?:\\s*[–-]\\s*(\\d+))?\\s*min(?:\\s|$)")

/** Worked on both sides: "per leg", "per side", "each side" or "8/side". */
private fun bothSides(reps: String): Boolean =
    reps.contains("per leg") || reps.contains("/side") || reps.contains("per side") || reps.contains("each side")

/**
 * A set held or worked against the clock: "30 s" → 30 s once, "30–40 s" → 35 s,
 * "30 s per side" → 30 s on each side, "5 min" → 300 s (a warm-up or a cardio block). Null for reps ("8–10").
 */
fun timedWork(reps: String): TimedWork? {
    TIMED_SET.find(reps)?.let { match ->
        val low = match.groupValues[1].toInt()
        val high = match.groupValues[2].toIntOrNull() ?: low
        return TimedWork(((low + high) / 2.0).roundToInt(), if (bothSides(reps)) 2 else 1)
    }
    val minutes = TIMED_MINUTES.find(reps) ?: return null
    val low = minutes.groupValues[1].toInt()
    val high = minutes.groupValues[2].toIntOrNull() ?: low
    return TimedWork(((low + high) * 30.0).roundToInt(), 1)
}

/** The seconds of one side of a timed set: "45 s", or "5 min" for whole minutes. */
fun timedLabel(work: TimedWork): String =
    if (work.seconds >= 60 && work.seconds % 60 == 0) "${work.seconds / 60} min" else "${work.seconds} s"

/** Middle of a rep prescription, doubled for "per leg" and "/side". Null for timed work. */
fun repsPerSet(reps: String): Double? {
    if (reps.contains("min") || timedWork(reps) != null) return null
    val numbers = Regex("\\d+").findAll(reps).map { it.value.toInt() }.toList()
    if (numbers.isEmpty()) return null
    val middle = (numbers.first() + numbers.last()) / 2.0
    return if (bothSides(reps)) middle * 2 else middle
}

/** Middle of a rest prescription in seconds: "2–3 min" → 150, "60–90 s" → 75, "—" → 0. */
fun restMiddleSeconds(rest: String): Int {
    val numbers = Regex("\\d+").findAll(rest).map { it.value.toInt() }.toList()
    if (numbers.isEmpty()) return 0
    val middle = (numbers.first() + numbers.last()) / 2.0
    return (if (rest.contains("min")) middle * 60 else middle).roundToInt()
}

/** Estimated seconds for one exercise with this prescription. */
fun exerciseSeconds(rx: Prescription): Int {
    timedWork(rx.reps)?.let { work ->
        val perSet = work.total + TIMED_SET_SETUP_SECONDS * work.sides + restMiddleSeconds(rx.rest)
        return rx.sets * perSet
    }
    val reps = repsPerSet(rx.reps)
    if (reps == null) {
        val minutes = Regex("\\d+").find(rx.reps)?.value?.toInt() ?: 0
        return minutes * 60
    }
    val perSet = reps * SECONDS_PER_REP + SET_SETUP_SECONDS + restMiddleSeconds(rx.rest)
    return (rx.sets * perSet).roundToInt()
}

/** Estimated seconds for the whole session of [exercises] in [week]. */
fun sessionSeconds(program: TrainingProgram, week: Int, exercises: List<PlanExercise>, light: Boolean): Int =
    exercises.sumOf { exerciseSeconds(prescriptionFor(program, week, it, light)) }

/** Average session length of a program in its first week, for the plan cards. Easy cardio days do not count. */
fun programSessionSeconds(program: TrainingProgram): Int {
    val days = program.days.filter { it.exercises.isNotEmpty() && !it.zone2 }
    if (days.isEmpty()) return 0
    return days.sumOf { sessionSeconds(program, 1, exercisesFor(program, it.id, 1), light = false) } / days.size
}

/** "≈ 8 min", "≈ 1 h 05". Rounded to the minute, at least 1 min. */
fun durationLabel(seconds: Int): String {
    val minutes = maxOf(1, (seconds / 60.0).roundToInt())
    return if (minutes < 60) "≈ $minutes min" else "≈ ${minutes / 60} h ${pad2(minutes % 60)}"
}
