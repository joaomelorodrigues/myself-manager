package com.myself.app.treino

import kotlin.math.roundToInt

/*
 * How long an exercise and a whole session take, from what the plan prescribes.
 *
 * Each set is its reps at a controlled ~4 s each plus ~15 s to get into position, then
 * the prescribed rest. The rest after the last set counts too: it is the walk to the next
 * station. Timed work ("30 min") counts its minutes. Ranges use their middle.
 */

const val SECONDS_PER_REP = 4
const val SET_SETUP_SECONDS = 15

/** Middle of a rep prescription, doubled for "por perna" and "/lado". Null for timed work. */
fun repsPerSet(reps: String): Double? {
    if (reps.contains("min")) return null
    val numbers = Regex("\\d+").findAll(reps).map { it.value.toInt() }.toList()
    if (numbers.isEmpty()) return null
    val middle = (numbers.first() + numbers.last()) / 2.0
    val bothSides = reps.contains("por perna") || reps.contains("/lado") || reps.contains("por lado")
    return if (bothSides) middle * 2 else middle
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

/** Average session length of a program in its first week, for the plan cards. */
fun programSessionSeconds(program: TrainingProgram): Int {
    val days = program.days.filter { it.exercises.isNotEmpty() }
    if (days.isEmpty()) return 0
    return days.sumOf { sessionSeconds(program, 1, it.exercises, light = false) } / days.size
}

/** "≈ 8 min", "≈ 1 h 05". Rounded to the minute, at least 1 min. */
fun durationLabel(seconds: Int): String {
    val minutes = maxOf(1, (seconds / 60.0).roundToInt())
    return if (minutes < 60) "≈ $minutes min" else "≈ ${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
}
