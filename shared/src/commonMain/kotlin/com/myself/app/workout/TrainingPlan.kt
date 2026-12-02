package com.myself.app.workout

import com.myself.app.platform.isAfter
import com.myself.app.platform.isBefore
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusWeeks
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Monday 9 Nov 2026, week 1 of the first 12-week plan. Also the start of an active plan saved without one. */
val PLAN_START: LocalDate = LocalDate(2026, 11, 9)

const val PLAN_WEEKS = 12

enum class DayKey { A, B, C, Z }

enum class Role { P, S, A }

/**
 * The exercise the old "Swap exercise" action switched to. The app no longer offers the swap;
 * this stays so sessions saved with a swapped exercise still find their animation, rest and hints.
 */
data class Substitute(
    val id: String,
    val title: String,
    val name: String,
    val equip: String,
    val gif: String,
)

data class PlanExercise(
    val id: String,
    val title: String,
    val name: String,
    val target: String,
    val secondary: String,
    val equip: String,
    val role: Role,
    /** Overrides the phase rep range: "per leg", "8/side", "8–12". */
    val repNote: String?,
    val steps: List<String>,
    val gif: String,
    val substitute: Substitute,
    val legs: Boolean,
    /** Done against the clock: the plan gives seconds ("30 s") or minutes ("5 min") instead of reps. */
    val timed: Boolean = false,
    /** The same dose in every phase, whatever the role: warm-up, cool-down and steady cardio. */
    val fixed: Prescription? = null,
    /**
     * The dose a plan of your own sets for this exercise ("Create my plan"). Unlike [fixed], a
     * light day drops a set and one effort point, as in the library plans.
     */
    val dose: Prescription? = null,
    /** A note of your own for this exercise, shown with its dose. */
    val note: String? = null,
)

data class Prescription(
    val sets: Int,
    val reps: String,
    val rpe: String,
    val rest: String,
)

data class Phase(
    val key: String,
    val name: String,
)

private data class Rx(val sets: Int, val reps: String, val rpe: String, val rest: String)

private val RX: Map<String, Map<Role, Rx>> = mapOf(
    "F1" to mapOf(
        Role.P to Rx(3, "8–10", "6–7", "2 min"),
        Role.S to Rx(3, "10–12", "7", "90 s"),
        Role.A to Rx(2, "12–15", "7", "60 s"),
    ),
    "F2" to mapOf(
        Role.P to Rx(4, "6–8", "7–8", "2–3 min"),
        Role.S to Rx(3, "8–10", "8", "90 s"),
        Role.A to Rx(3, "10–15", "8", "60 s"),
    ),
    "DL" to mapOf(
        Role.P to Rx(2, "6–8", "6", "2 min"),
        Role.S to Rx(2, "8–10", "6", "90 s"),
        Role.A to Rx(2, "10–12", "6", "60 s"),
    ),
    "F3" to mapOf(
        Role.P to Rx(4, "5–6", "8", "3 min"),
        Role.S to Rx(3, "6–8", "8", "2 min"),
        Role.A to Rx(3, "8–12", "8–9", "60–90 s"),
    ),
    "W12" to mapOf(
        Role.P to Rx(3, "5", "7–8", "3 min"),
        Role.S to Rx(3, "8", "7", "2 min"),
        Role.A to Rx(2, "10", "7", "60 s"),
    ),
)

private val Z2_MINUTES = mapOf("F1" to 30, "F2" to 35, "DL" to 30, "F3" to 40, "W12" to 40)

private val WEEK_LABELS = listOf(
    "9 Nov", "16 Nov", "23 Nov", "30 Nov", "7 Dec", "14 Dec",
    "21 Dec", "28 Dec", "4 Jan", "11 Jan", "18 Jan", "25 Jan",
)

fun phaseOf(week: Int): Phase = when {
    week <= 4 -> Phase("F1", "Phase 1 · Base and technique")
    week <= 7 -> Phase("F2", "Phase 2 · Hypertrophy")
    week == 8 -> Phase("DL", "Deload")
    week <= 11 -> Phase("F3", "Phase 3 · Strength-hypertrophy")
    else -> Phase("W12", "Week 12 · Consolidate and measure")
}

fun weekLabel(week: Int): String = WEEK_LABELS.getOrElse(week - 1) { "" }

fun prescription(week: Int, exercise: PlanExercise, day: DayKey, light: Boolean): Prescription =
    phasePrescription(phaseOf(week).key, exercise, light, zone2 = day == DayKey.Z)

internal fun phasePrescription(
    phaseKey: String,
    exercise: PlanExercise,
    light: Boolean,
    zone2: Boolean,
): Prescription {
    if (zone2 || exercise.id == "3666") {
        val minutes = if (light) 30 else Z2_MINUTES.getValue(phaseKey)
        return Prescription(sets = 1, reps = "$minutes min", rpe = "3–4", rest = "—")
    }
    val base = RX.getValue(phaseKey).getValue(exercise.role)
    return shapeDose(Prescription(base.sets, base.reps, base.rpe, base.rest), exercise, light)
}

/**
 * The phase dose fitted to one exercise: "per leg" and "per side" go after the phase's reps or
 * seconds, any other note replaces them. The light day drops a set (never below two) and one RPE point.
 */
internal fun shapeDose(base: Prescription, exercise: PlanExercise, light: Boolean): Prescription {
    val reps = when (exercise.repNote) {
        "per leg", "per side" -> "${base.reps} ${exercise.repNote}"
        null -> base.reps
        else -> exercise.repNote
    }
    val sets = if (light) maxOf(2, base.sets - 1) else base.sets
    val rpe = if (light) "${base.rpe} (−1)" else base.rpe
    return Prescription(sets, reps, rpe, base.rest)
}

/** Top of a rep range such as "8–10" or "8–10 per leg". Null for timed work ("30 min", "40 s"). */
fun topReps(reps: String): Int? {
    if (reps.contains("min") || timedWork(reps) != null) return null
    val numbers = Regex("\\d+").findAll(reps).map { it.value.toInt() }.toList()
    return numbers.maxOrNull()
}

/** Rest before the next set, in seconds. A range uses the lower bound. */
fun restSeconds(rest: String): Int? {
    val match = Regex("(\\d+)").find(rest) ?: return null
    val value = match.groupValues[1].toInt()
    return if (rest.contains("min")) value * 60 else value
}

data class PlanDay(val key: DayKey, val label: String, val weekday: String, val exercises: List<PlanExercise>)

internal fun sub(id: String, title: String, name: String, equip: String, gif: String) =
    Substitute(id, title, name, equip, gif)

internal fun ex(
    id: String,
    title: String,
    name: String,
    target: String,
    secondary: String,
    equip: String,
    role: Role,
    steps: List<String>,
    gif: String,
    substitute: Substitute,
    repNote: String? = null,
    legs: Boolean = false,
    timed: Boolean = false,
    fixed: Prescription? = null,
) = PlanExercise(id, title, name, target, secondary, equip, role, repNote, steps, gif, substitute, legs, timed, fixed)

/**
 * The days of the first 12-week plan ([FULL_BODY_PLAN_ID]). That plan left the library; it stays here so
 * sessions saved with it keep their exercises, animations and doses (LegacyPrograms.kt).
 */
val PLAN_DAYS: Map<DayKey, PlanDay> = mapOf(
    DayKey.A to PlanDay(DayKey.A, "Workout A", "Monday", listOf(
        ex("0043", "Barbell squat", "barbell full squat", "Glutes", "quads, hamstrings, calves, core", "Barbell", Role.P,
            listOf("Bar on your upper back, feet shoulder-width apart.", "Hips back and down until your thighs are parallel.", "Knees in line with your feet; drive up through your heels."),
            "0043-qXTaZnJ.gif", sub("0739", "Leg press 45°", "sled 45° leg press", "Machine", "0739-10Z2DXU.gif"), legs = true),
        ex("0025", "Barbell bench press", "barbell bench press", "Chest", "triceps, shoulders", "Barbell", Role.P,
            listOf("Lie down, feet on the floor, grip slightly wider than your shoulders.", "Lower the bar slowly to your chest, elbows close to your body.", "Press until your arms are straight."),
            "0025-EIeI8Vf.gif", sub("0289", "Dumbbell bench press", "dumbbell bench press", "Dumbbells", "0289-SpYC0Kp.gif")),
        ex("0861", "Seated cable row", "cable seated row", "Upper back", "biceps, forearms", "Cable", Role.S,
            listOf("Sit with your knees slightly bent and your back straight.", "Pull the handles to your body, squeezing your shoulder blades.", "Pause and return slowly."),
            "0861-fUBheHs.gif", sub("1350", "Seated machine row", "lever seated row", "Machine", "1350-7I6LNUG.gif")),
        ex("0334", "Lateral raise", "dumbbell lateral raise", "Shoulders", "traps", "Dumbbells", Role.A,
            listOf("Stand with the dumbbells at your sides, core tight.", "Raise your arms out to the sides to shoulder height.", "Elbows slightly bent; lower slowly."),
            "0334-DsgkuIt.gif", sub("0178", "Cable lateral raise", "cable lateral raise", "Cable", "0178-goJ6ezq.gif")),
        ex("0200", "Rope triceps pushdown", "cable pushdown (with rope attachment)", "Triceps", "forearms", "Cable", Role.A,
            listOf("Rope on the high pulley, elbows tucked in.", "Push down until your arms are straight.", "Return slowly without moving your upper arms."),
            "0200-dU605di.gif", sub("0201", "Bar triceps pushdown", "cable pushdown", "Cable", "0201-3ZflifB.gif")),
        ex("0276", "Dead bug", "dead bug", "Abs", "hip flexors, lower back", "Body weight", Role.A,
            listOf("On your back, arms up, hips and knees at 90°.", "Lower back pressed to the floor.", "Extend the opposite arm and leg, return and alternate."),
            "0276-iny3m5y.gif", sub("2135", "Weighted plank", "weighted front plank", "Weight", "2135-VBAWRPG.gif"), repNote = "8/side"),
    )),
    DayKey.B to PlanDay(DayKey.B, "Workout B", "Wednesday", listOf(
        ex("0085", "Romanian deadlift", "barbell romanian deadlift", "Glutes", "hamstrings, lower back", "Barbell", Role.P,
            listOf("Stand with the bar against your thighs, knees slightly bent.", "Hinge at the hips with a straight back, bar close to your legs.", "When you feel your hamstrings, push your hips forward and squeeze your glutes."),
            "0085-wQ2c4XD.gif", sub("1459", "Dumbbell Romanian deadlift", "dumbbell romanian deadlift", "Dumbbells", "1459-rR0LJzx.gif"), legs = true),
        ex("0198", "Lat pulldown", "cable pulldown", "Lats", "biceps, forearms", "Cable", Role.P,
            listOf("Adjust the knee pad; grip slightly wider than your shoulders.", "Lean back slightly, core tight.", "Pull the bar to your chest, squeezing your shoulder blades; let it up slowly."),
            "0198-RVwzP10.gif", sub("0017", "Assisted pull-up", "assisted pull-up", "Machine", "0017-kiJ4Z2K.gif")),
        ex("0405", "Seated shoulder press", "dumbbell seated shoulder press", "Shoulders", "triceps, upper back", "Dumbbells", Role.S,
            listOf("Sit with the dumbbells at shoulder height, palms forward.", "Press up until your arms are straight.", "Lower slowly to your shoulders."),
            "0405-znQUdHY.gif", sub("0603", "Machine shoulder press", "lever shoulder press", "Machine", "0603-67n3r98.gif")),
        ex("0410", "Bulgarian split squat", "dumbbell single leg split squat", "Quads", "glutes, hamstrings, calves", "Dumbbells", Role.S,
            listOf("Rear foot on a bench, a dumbbell in each hand.", "Bend your front knee and lower until that thigh is parallel.", "Drive up through your front heel; switch legs."),
            "0410-qx4fgX7.gif", sub("0336", "Dumbbell lunge", "dumbbell lunge", "Dumbbells", "0336-RRWFUcw.gif"), repNote = "per leg", legs = true),
        ex("0294", "Biceps curl", "dumbbell biceps curl", "Biceps", "forearms", "Dumbbells", Role.A,
            listOf("Stand with your arms straight, palms forward.", "Curl the dumbbells up without moving your upper arms.", "Squeeze at the top and lower slowly."),
            "0294-NbVPDMW.gif", sub("0315", "Incline curl", "dumbbell incline biceps curl", "Dumbbells", "0315-F3xgbjF.gif")),
        ex("0472", "Hanging leg raise", "hanging leg raise", "Abs", "hip flexors", "Body weight", Role.A,
            listOf("Hang from the bar, arms straight.", "Raise your straight legs to horizontal (or as far as you can).", "Pause and lower slowly, without swinging."),
            "0472-I3tsCnC.gif", sub("0175", "Kneeling cable crunch", "cable kneeling crunch", "Cable", "0175-WW95auq.gif"), repNote = "8–12"),
    )),
    DayKey.C to PlanDay(DayKey.C, "Workout C", "Friday", listOf(
        ex("0739", "Leg press 45°", "sled 45° leg press", "Glutes", "quads, hamstrings, calves", "Machine", Role.P,
            listOf("Back against the pad, feet shoulder-width apart.", "Push the platform away without locking your knees.", "Bend your knees to lower slowly."),
            "0739-10Z2DXU.gif", sub("0743", "Hack squat", "sled hack squat", "Machine", "0743-Qa55kX1.gif"), legs = true),
        ex("0314", "Incline dumbbell press", "dumbbell incline bench press", "Chest", "shoulders, triceps", "Dumbbells", Role.S,
            listOf("Bench at 30–45°, back supported.", "Lower the dumbbells beside your chest.", "Press until your arms are straight."),
            "0314-ns0SIbU.gif", sub("1299", "Incline machine press", "lever incline chest press", "Machine", "1299-jHAnWmT.gif")),
        ex("0293", "Bent-over dumbbell row", "dumbbell bent over row", "Upper back", "biceps, forearms", "Dumbbells", Role.S,
            listOf("Hinge at the hips, back straight, knees bent.", "Pull the dumbbells to your chest, squeezing your shoulder blades.", "Pause and lower slowly."),
            "0293-BJ0Hz5L.gif", sub("0027", "Bent-over barbell row", "barbell bent over row", "Barbell", "0027-eZyBC3j.gif")),
        ex("0586", "Lying leg curl", "lever lying leg curl", "Hamstrings", "calves", "Machine", Role.A,
            listOf("Lie face down, heels under the pad.", "Bend your legs without lifting your hips.", "Pause and lower slowly."),
            "0586-17lJ1kr.gif", sub("0599", "Seated leg curl", "lever seated leg curl", "Machine", "0599-Zg3XY7P.gif"), legs = true),
        ex("0203", "Rope rear delt row", "cable rear delt row (with rope)", "Shoulders", "traps, rhomboids, biceps", "Cable", Role.A,
            listOf("Rope on the pulley, palms facing each other.", "Pull the rope towards your chest or face, elbows high.", "Squeeze your shoulder blades and return slowly."),
            "0203-wqNPGCg.gif", sub("2292", "Dumbbell rear delt raise", "dumbbell rear delt raise", "Dumbbells", "2292-mu5Guxt.gif")),
        ex("0605", "Standing machine calf raise", "lever standing calf raise", "Calves", "soleus, ankle stabilisers", "Machine", Role.A,
            listOf("Shoulders under the pads, feet shoulder-width apart.", "Raise your heels as high as you can.", "Pause and lower slowly into a stretch."),
            "0605-ykUOVze.gif", sub("1385", "Leg press calf raise", "lever seated squat calf raise on leg press machine", "Machine", "1385-IeDEXTe.gif"), legs = true),
    )),
    DayKey.Z to PlanDay(DayKey.Z, "Zone 2", "Saturday", listOf(
        ex("3666", "Incline treadmill walk", "walking on incline treadmill", "Cardio", "quads, hamstrings, calves", "Treadmill", Role.A,
            listOf("Incline 6–10%, at a pace where you can still speak in full sentences.", "Back straight, without holding the rails.", "Last 3 min: lower the incline and the speed."),
            "3666-rjiM4L3.gif", sub("0798", "Stationary bike", "stationary bike walk", "Exercise bike", "0798-a8VDgLw.gif")),
    )),
)

val MAIN_LIFTS: List<Pair<String, DayKey>> = listOf(
    "0043" to DayKey.A,
    "0025" to DayKey.A,
    "0085" to DayKey.B,
    "0198" to DayKey.B,
    "0739" to DayKey.C,
)

/**
 * Any exercise the app has ever planned, by dataset id: the library plans first, then the retired
 * ones, then your own plans and the catalogue. An exercise's own id wins over a plan that only
 * listed it as the old swap, so the leg press is the leg press and not the squat it once replaced.
 */
fun exerciseById(id: String): PlanExercise? {
    val known = ALL_PROGRAMS.asSequence().flatMap { it.days.asSequence() }.flatMap { it.allExercises().asSequence() } +
        PLAN_DAYS.values.asSequence().flatMap { it.exercises.asSequence() }
    return known.firstOrNull { it.id == id } ?: known.firstOrNull { it.substitute.id == id }
        // Your own plans, then the whole catalogue: a session of a plan you edited or deleted still has its exercises.
        ?: CustomPlanRegistry.exercise(id)
        ?: Catalog.getBlocking()?.byId(id)?.toPlanExercise()
}

fun planExercise(day: DayKey, id: String): PlanExercise? =
    PLAN_DAYS.getValue(day).exercises.firstOrNull { it.id == id }

/** Week 1–12 containing [date]. Dates before the plan stay on week 1. */
fun weekNumber(date: LocalDate): Int {
    if (date.isBefore(PLAN_START)) return 1
    val weeks = PLAN_START.daysUntil(date) / 7 + 1
    return weeks.coerceAtMost(PLAN_WEEKS)
}

fun scheduledDay(date: LocalDate): DayKey? = when (date.dayOfWeek) {
    DayOfWeek.MONDAY -> DayKey.A
    DayOfWeek.WEDNESDAY -> DayKey.B
    DayOfWeek.FRIDAY -> DayKey.C
    DayOfWeek.SATURDAY -> DayKey.Z
    else -> null
}

/**
 * Session to open for [today]: that day's A/B/C/Z when it is a training day,
 * otherwise the next one. Before 9 Nov 2026 this is week 1, workout A.
 */
fun planEnd(): LocalDate = PLAN_START.plusWeeks(PLAN_WEEKS.toLong()).minusDays(1)

fun selectionFor(today: LocalDate): Pair<Int, DayKey> {
    if (today.isBefore(PLAN_START)) return 1 to DayKey.A
    if (today.isAfter(planEnd())) return PLAN_WEEKS to DayKey.Z
    var date = today
    repeat(8) {
        val day = scheduledDay(date)
        if (day != null && !date.isAfter(planEnd())) return weekNumber(date) to day
        date = date.plusDays(1)
    }
    return PLAN_WEEKS to DayKey.Z
}


data class WeightHint(val keepKg: Double, val addKg: Double?, val message: String)

/**
 * Double progression: every completed set at the top of the rep range means
 * +2.5 kg on upper-body lifts and +5 kg on leg lifts. Otherwise keep the load
 * and add reps. Timed work (cardio minutes, holds in seconds) has no load hint.
 */
fun progressionHint(exercise: PlanExercise, repsLabel: String, sets: List<LoggedSet>): WeightHint? {
    if (repsLabel.contains("min") || timedWork(repsLabel) != null) return null
    val done = sets.filter { it.done }
    if (done.isEmpty() || done.size < sets.size) return null
    val top = topReps(repsLabel) ?: return null
    val kg = done.mapNotNull { it.kg }.maxOrNull() ?: return null
    val allAtTop = done.all { (it.reps ?: 0) >= top }
    if (!allAtTop) {
        return WeightHint(kg, null, "Keep ${formatKg(kg)} kg and add reps.")
    }
    val add = if (exercise.legs) 5.0 else 2.5
    val next = kg + add
    return WeightHint(kg, add, "Go up to ${formatKg(next)} kg (+${formatKg(add)}).")
}

fun formatKg(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()

data class Readiness(
    val sleepHours: Double?,
    val hrvMs: Double?,
    val restingHr: Int?,
) {
    val signals: List<String> = buildList {
        if (sleepHours != null && sleepHours < 6.0) add("Sleep under 6 h")
        if (hrvMs != null && hrvMs < 55.0) add("HRV under 55 ms")
        if (restingHr != null && restingHr >= 55) add("Resting HR ≥ 55 bpm")
    }
    val suggestLight: Boolean get() = signals.size == 1
    val suggestWalk: Boolean get() = signals.size >= 2
}
