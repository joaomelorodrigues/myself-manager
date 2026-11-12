package com.myself.app.treino

import com.myself.app.platform.isAfter
import com.myself.app.platform.isBefore
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusWeeks
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber

data class ProgramDay(
    val id: String,
    val label: String,
    val weekdayName: String,
    /** The session in the first phase (stage 0). */
    val exercises: List<PlanExercise>,
    /**
     * Harder versions of the same session for later phases: stage 1 is `stages[0]`, and so on.
     * Each list keeps the order of [exercises], with some exercises swapped for a progression.
     */
    val stages: List<List<PlanExercise>> = emptyList(),
    /** Easy cardio (zone 2): not a gym day for nutrition, and left out of the card's session length. */
    val zone2: Boolean = false,
)

/**
 * Weeks up to [untilWeek] use the doses of [key]. [stage] picks the day's exercise list (0 = [ProgramDay.exercises]).
 * [about] says in one or two sentences what the phase asks for; the plan page shows it under the phase chips.
 */
data class PhaseBand(
    val untilWeek: Int,
    val key: String,
    val name: String,
    val stage: Int = 0,
    val about: String = "",
)

/**
 * Doses for plans outside the gym tables: phase key → role → sets, reps, effort and rest.
 * [timed] holds the doses for exercises done against the clock, with seconds in place of reps.
 */
data class Dosing(
    val reps: Map<String, Map<Role, Prescription>>,
    val timed: Map<String, Map<Role, Prescription>>,
)

data class TrainingProgram(
    val id: String,
    val name: String,
    val goal: String,
    val level: String,
    val daysPerWeek: Int,
    val weeks: Int,
    val sessionMinutes: Int,
    val summary: String,
    val recommended: Boolean = false,
    val reason: String? = null,
    val days: List<ProgramDay>,
    /** Monday-first. -1 is rest. Index points at [days]. */
    val pattern: List<Int>,
    val altPattern: List<Int>? = null,
    val phases: List<PhaseBand>,
    val linear: Boolean = false,
    /** Done at home with the body's weight and, at most, a chair, a wall, a step or a towel. */
    val home: Boolean = false,
    /** Its own dose tables. Null for the first gym plans, which use the shared phase tables. */
    val dosing: Dosing? = null,
    /** What the card says about the week, when "N dias" is not enough ("3 dias + cardio"). */
    val rhythmLabel: String? = null,
    /** A plan you built ("Criar o meu plano"): each exercise carries its own dose. */
    val custom: Boolean = false,
)

data class SessionPick(val week: Int, val dayId: String, val date: LocalDate)

const val GYM_PLAN_ID = "ginasio-12"
const val HOME_PLAN_ID = "casa-12"

/** The library: one plan for the gym (recommended) and one for home (`GymPlan.kt`, `HomePrograms.kt`). */
val PROGRAMS: List<TrainingProgram> by lazy { listOf(GYM_PLAN, HOME_PLAN) }

/** The library and every plan that left it, so sessions saved with an old plan still find their exercises. */
val ALL_PROGRAMS: List<TrainingProgram> by lazy { PROGRAMS + LEGACY_PROGRAMS }

/**
 * A plan by id: the library, the retired plans, then your own (CustomPlanRegistry, deleted ones
 * included so their sessions keep their days). An id the app does not know reads as the plan
 * that replaces it. That is for saved sessions: the active plan is looked up with [findProgram]
 * (`ActivePlan.program()`), so an unknown one is no plan, not the gym plan.
 */
fun programById(id: String): TrainingProgram =
    findProgram(id) ?: PROGRAMS.first { it.id == currentPlanId(id) }

/** A plan the app knows by this exact id, or null. Never falls back to another plan. */
fun findProgram(id: String): TrainingProgram? =
    ALL_PROGRAMS.firstOrNull { it.id == id } ?: CustomPlanRegistry.program(id)

/**
 * The library plan for [id]: itself while it is in the library or is one of your plans, otherwise
 * the new plan of the same kind. Every old gym plan becomes the gym plan, every old at-home plan
 * the home plan; a plan of yours that was deleted becomes the gym plan.
 */
fun currentPlanId(id: String): String {
    if (PROGRAMS.any { it.id == id }) return id
    if (CustomPlanRegistry.isLive(id)) return id
    val home = LEGACY_PROGRAMS.firstOrNull { it.id == id }?.home ?: id.startsWith("casa")
    return if (home) HOME_PLAN_ID else GYM_PLAN_ID
}

/** "12 sem.", or "Sem fim" for a plan of yours without an end. */
fun TrainingProgram.weeksChip(): String = if (weeks >= ENDLESS_WEEKS) "Sem fim" else "$weeks sem."

/** What the card shows about the week. */
fun TrainingProgram.rhythm(): String = rhythmLabel ?: "$daysPerWeek dias"

/** The animation that stands for a session: its first real exercise, not the warm-up. */
fun heroGif(exercises: List<PlanExercise>): String? =
    (exercises.firstOrNull { it.fixed == null } ?: exercises.firstOrNull())?.gif

/**
 * The same dose in every phase and on a light day, against the clock: warm-up, cool-down and
 * steady cardio ("5 min", "30 s por lado"). No rest after it.
 */
internal fun PlanExercise.always(reps: String, rpe: String, sets: Int = 1): PlanExercise =
    copy(role = Role.A, timed = true, repNote = null, fixed = Prescription(sets, reps, rpe, "—"))

fun phaseFor(program: TrainingProgram, week: Int): Phase {
    val band = program.phases.firstOrNull { week <= it.untilWeek } ?: program.phases.last()
    return Phase(band.key, band.name)
}

fun prescriptionFor(program: TrainingProgram, week: Int, exercise: PlanExercise, light: Boolean): Prescription {
    // Warm-up, cool-down and steady cardio keep their dose in every phase and on a light day.
    exercise.fixed?.let { return it }
    // A plan of your own: the dose you wrote, one set and one effort point lighter on a light day.
    exercise.dose?.let { return if (light) lighterDose(it) else it }
    if (program.linear) {
        val heavy = phaseFor(program, week).key != "DL"
        val sets = if (exercise.id == "0032") 1 else if (light) 3 else if (heavy) 5 else 3
        val rpe = if (light) "7 (−1)" else if (heavy) "8" else "6"
        return Prescription(sets, "5", rpe, "3 min")
    }
    program.dosing?.let { dosing ->
        val table = if (exercise.timed) dosing.timed else dosing.reps
        val base = table.getValue(phaseFor(program, week).key).getValue(exercise.role)
        return shapeDose(base, exercise, light)
    }
    return phasePrescription(phaseFor(program, week).key, exercise, light, zone2 = exercise.id == "3666")
}

/**
 * Your own dose on a light day: one set fewer (never below what a one- or two-set exercise has)
 * and one effort point lower, when the plan gives an effort at all.
 */
internal fun lighterDose(dose: Prescription): Prescription = dose.copy(
    sets = if (dose.sets > 2) dose.sets - 1 else dose.sets,
    rpe = if (dose.rpe.isBlank()) dose.rpe else "${dose.rpe} (−1)",
)

/** Exercise list of the phase [week] falls in. */
fun TrainingProgram.stageFor(week: Int): Int =
    (phases.firstOrNull { week <= it.untilWeek } ?: phases.last()).stage

/** The day's exercises at [stage]; a stage the day does not define falls back to the nearest earlier one. */
fun ProgramDay.exercisesAt(stage: Int): List<PlanExercise> =
    if (stage <= 0 || stages.isEmpty()) exercises else stages[minOf(stage, stages.size) - 1]

/** Every exercise this day uses in any phase, once each. Saved sessions are matched against these. */
fun ProgramDay.allExercises(): List<PlanExercise> =
    (exercises + stages.flatten()).distinctBy { it.id }

/** The session [dayId] in [week], with the exercises of that week's phase. */
fun exercisesFor(program: TrainingProgram, dayId: String, week: Int): List<PlanExercise> =
    program.days.firstOrNull { it.id == dayId }?.exercisesAt(program.stageFor(week)).orEmpty()

/** True when later phases swap exercises for harder versions. */
val TrainingProgram.staged: Boolean get() = days.any { it.stages.isNotEmpty() }

/** Weeks of each exercise stage, in order: stage 0 → 1..3, stage 1 → 4..8. Consecutive bands with the same stage merge. */
fun stageWeeks(program: TrainingProgram): List<Pair<Int, IntRange>> {
    val out = mutableListOf<Pair<Int, IntRange>>()
    var from = 1
    program.phases.forEach { band ->
        val last = out.lastOrNull()
        if (last != null && last.first == band.stage) {
            out[out.lastIndex] = band.stage to (last.second.first..band.untilWeek)
        } else {
            out += band.stage to (from..band.untilWeek)
        }
        from = band.untilWeek + 1
    }
    return out
}

/** Each phase with its weeks, in order: the plan page has one chip per phase. */
fun phaseWeeks(program: TrainingProgram): List<Pair<PhaseBand, IntRange>> {
    var from = 1
    return program.phases.map { band ->
        val weeks = from..band.untilWeek
        from = band.untilWeek + 1
        band to weeks
    }
}

fun programExercise(program: TrainingProgram, dayId: String, exerciseId: String): PlanExercise? =
    program.days.firstOrNull { it.id == dayId }?.allExercises()?.firstOrNull { it.id == exerciseId }

fun weekOf(start: LocalDate, date: LocalDate, weeks: Int): Int {
    if (date.isBefore(start)) return 1
    val count = start.daysUntil(date) / 7 + 1
    return count.coerceIn(1, weeks)
}

fun slotOn(
    program: TrainingProgram,
    start: LocalDate,
    date: LocalDate,
): SessionPick? {
    if (date.isBefore(start)) return null
    val end = start.plusWeeks(program.weeks.toLong()).minusDays(1)
    if (date.isAfter(end)) return null
    val week = weekOf(start, date, program.weeks)
    val pattern = if (program.altPattern != null && week % 2 == 0) program.altPattern else program.pattern
    val index = pattern[date.dayOfWeek.isoDayNumber - 1]
    if (index < 0) return null
    return SessionPick(week, program.days[index].id, date)
}

/**
 * The session after [today]. When today is itself a training day, this is the
 * following one, so Hoje does not repeat the hero in "Próximo treino".
 */
fun nextWorkout(
    program: TrainingProgram,
    start: LocalDate,
    today: LocalDate,
): SessionPick {
    val upcoming = pickSession(program, start, today)
    if (upcoming.date != today) return upcoming
    val end = start.plusWeeks(program.weeks.toLong()).minusDays(1)
    var date = today.plusDays(1)
    while (!date.isAfter(end)) {
        slotOn(program, start, date)?.let { return it }
        date = date.plusDays(1)
    }
    return upcoming
}

fun pickSession(
    program: TrainingProgram,
    start: LocalDate,
    today: LocalDate,
): SessionPick {
    val end = start.plusWeeks(program.weeks.toLong()).minusDays(1)
    if (today.isBefore(start)) {
        var date = start
        repeat(7) {
            slotOn(program, start, date)?.let { return it }
            date = date.plusDays(1)
        }
    }
    val cursor = if (today.isAfter(end)) end else today
    val forward = !today.isAfter(end)
    var date = cursor
    repeat(8) {
        slotOn(program, start, date)?.let { return it }
        date = if (forward) date.plusDays(1) else date.minusDays(1)
    }
    return SessionPick(program.weeks, program.days.last().id, end)
}

fun dateOf(
    program: TrainingProgram,
    start: LocalDate,
    week: Int,
    dayId: String,
): LocalDate {
    val monday = start.plusWeeks((week - 1).toLong()).mondayOfWeek()
    val pattern = if (program.altPattern != null && week % 2 == 0) program.altPattern else program.pattern
    val dayIndex = program.days.indexOfFirst { it.id == dayId }
    val offset = pattern.indexOf(dayIndex).coerceAtLeast(0)
    return monday.plusDays(offset.toLong())
}

/** Monday of the ISO week holding this date (java `with(DayOfWeek.MONDAY)`). */
internal fun LocalDate.mondayOfWeek(): LocalDate = minusDays(dayOfWeek.isoDayNumber - 1)

private val SHORT_DAYS = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

/** Weekdays this session falls on in the plan's usual week, e.g. "Seg · Qui". */
fun sessionChipLabel(program: TrainingProgram, dayId: String): String {
    val hits = program.pattern.mapIndexedNotNull { index, slot ->
        if (program.days.getOrNull(slot)?.id == dayId) SHORT_DAYS[index] else null
    }
    return if (hits.isEmpty()) "—" else hits.joinToString(" · ")
}
