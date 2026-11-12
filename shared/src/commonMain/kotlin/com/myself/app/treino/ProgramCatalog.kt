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
)

/** Weeks up to [untilWeek] use the doses of [key]. [stage] picks the day's exercise list (0 = [ProgramDay.exercises]). */
data class PhaseBand(val untilWeek: Int, val key: String, val name: String, val stage: Int = 0)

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
    /** Its own dose tables. Null for the gym plans, which use the shared phase tables. */
    val dosing: Dosing? = null,
)

data class SessionPick(val week: Int, val dayId: String, val date: LocalDate)

private val squat = PLAN_DAYS.getValue(DayKey.A).exercises[0]
private val bench = PLAN_DAYS.getValue(DayKey.A).exercises[1]
private val cableRow = PLAN_DAYS.getValue(DayKey.A).exercises[2]
private val lateral = PLAN_DAYS.getValue(DayKey.A).exercises[3]
private val pushdown = PLAN_DAYS.getValue(DayKey.A).exercises[4]
private val deadBug = PLAN_DAYS.getValue(DayKey.A).exercises[5]
private val rdl = PLAN_DAYS.getValue(DayKey.B).exercises[0]
private val pulldown = PLAN_DAYS.getValue(DayKey.B).exercises[1]
private val dbPress = PLAN_DAYS.getValue(DayKey.B).exercises[2]
private val bulgarian = PLAN_DAYS.getValue(DayKey.B).exercises[3]
private val curl = PLAN_DAYS.getValue(DayKey.B).exercises[4]
private val legRaise = PLAN_DAYS.getValue(DayKey.B).exercises[5]
private val legPress = PLAN_DAYS.getValue(DayKey.C).exercises[0]
private val incline = PLAN_DAYS.getValue(DayKey.C).exercises[1]
private val dbRow = PLAN_DAYS.getValue(DayKey.C).exercises[2]
private val legCurl = PLAN_DAYS.getValue(DayKey.C).exercises[3]
private val rearDelt = PLAN_DAYS.getValue(DayKey.C).exercises[4]
private val calf = PLAN_DAYS.getValue(DayKey.C).exercises[5]
private val zone2 = PLAN_DAYS.getValue(DayKey.Z).exercises[0]

private val barRow = dbRow.substitute.let {
    ex("0027", it.pt, it.name, "Costas (superior)", "bíceps, antebraços", it.equip, Role.P,
        listOf("Inclina pela anca, costas direitas, barra junto às pernas.", "Puxa a barra ao peito a juntar as omoplatas.", "Desce devagar sem arredondar a lombar."),
        it.gif, sub("0293", "Remada curvada com halteres", "dumbbell bent over row", "Halteres", "0293-BJ0Hz5L.gif"))
}

private val deadlift = ex(
    "0032", "Peso morto com barra", "barbell deadlift", "Glúteos", "isquiotibiais, lombar, antebraços", "Barra", Role.P,
    listOf("Pés à largura da anca, barra sobre o meio do pé.", "Peito alto, costas direitas, puxa a barra junto às pernas.", "No topo aperta os glúteos e desce pelo mesmo caminho."),
    "0032-ila4NZS.gif",
    sub("0085", "Peso morto romeno", "barbell romanian deadlift", "Barra", "0085-wQ2c4XD.gif"),
    legs = true,
)

private val ohp = ex(
    "1456", "Press militar com barra", "barbell standing close grip military press", "Deltoides", "tríceps, core", "Barra", Role.P,
    listOf("De pé, barra na parte da frente dos ombros, pega à largura dos ombros.", "Empurra a barra por cima da cabeça sem arquear a lombar.", "Desce até ao queixo e repete."),
    "1456-wdRZISl.gif",
    sub("0426", "Press de ombros com halteres", "dumbbell standing overhead press", "Halteres", "0426-A6wtbuL.gif"),
)

private val legExtension = ex(
    "0585", "Extensão de pernas", "lever leg extension", "Quadríceps", "gémeos", "Máquina", Role.A,
    listOf("Sentado, joelhos alinhados com o eixo da máquina.", "Estica as pernas sem levantar a anca.", "Desce devagar até alongar."),
    "0585-my33uHU.gif",
    sub("0410", "Agachamento búlgaro", "dumbbell single leg split squat", "Halteres", "0410-qx4fgX7.gif"),
    legs = true,
)

private fun day(id: String, label: String, weekday: String, exercises: List<PlanExercise>) =
    ProgramDay(id, label, weekday, exercises)

private val hypertrophyPhases = listOf(
    PhaseBand(3, "F1", "Base"),
    PhaseBand(6, "F2", "Hipertrofia"),
    PhaseBand(7, "DL", "Deload"),
    PhaseBand(8, "W12", "Consolidar"),
)

/** The gym plans first, then the at-home plans (`HomePrograms.kt`). */
val PROGRAMS: List<TrainingProgram> by lazy { GYM_PROGRAMS + HOME_PROGRAMS }

private val GYM_PROGRAMS: List<TrainingProgram> = listOf(
    TrainingProgram(
        id = "corpo-12",
        name = "Corpo inteiro 12 semanas",
        goal = "Músculo",
        level = "Iniciante",
        daysPerWeek = 4,
        weeks = 12,
        sessionMinutes = 55,
        summary = "Três dias de corpo inteiro e um sábado de zona 2. Técnica primeiro, depois mais carga.",
        recommended = true,
        reason = "Ainda estás a ganhar técnica e já treinas à segunda, quarta e sexta.",
        days = listOf(
            day("A", "Treino A", "Segunda", PLAN_DAYS.getValue(DayKey.A).exercises),
            day("B", "Treino B", "Quarta", PLAN_DAYS.getValue(DayKey.B).exercises),
            day("C", "Treino C", "Sexta", PLAN_DAYS.getValue(DayKey.C).exercises),
            day("Z", "Zona 2", "Sábado", PLAN_DAYS.getValue(DayKey.Z).exercises),
        ),
        pattern = listOf(0, -1, 1, -1, 2, 3, -1),
        phases = listOf(
            PhaseBand(4, "F1", "Fase 1 · Base e técnica"),
            PhaseBand(7, "F2", "Fase 2 · Hipertrofia"),
            PhaseBand(8, "DL", "Deload"),
            PhaseBand(11, "F3", "Fase 3 · Força-hipertrofia"),
            PhaseBand(12, "W12", "Semana 12 · Consolidar e medir"),
        ),
    ),
    TrainingProgram(
        id = "upper-lower",
        name = "Superior / inferior",
        goal = "Hipertrofia",
        level = "Intermédio",
        daysPerWeek = 4,
        weeks = 10,
        sessionMinutes = 60,
        summary = "Cada músculo duas vezes por semana. Segunda e quinta em cima, terça e sexta em baixo.",
        days = listOf(
            day("UA", "Superior A", "Segunda", listOf(bench, barRow, ohp, lateral, pushdown, curl)),
            day("LA", "Inferior A", "Terça", listOf(squat, rdl, legPress, legCurl, calf, legRaise)),
            day("UB", "Superior B", "Quinta", listOf(incline, pulldown, cableRow, dbPress, rearDelt, pushdown)),
            day("LB", "Inferior B", "Sexta", listOf(legPress, bulgarian, legExtension, rdl, calf, deadBug)),
        ),
        pattern = listOf(0, 1, -1, 2, 3, -1, -1),
        phases = listOf(
            PhaseBand(3, "F1", "Base"),
            PhaseBand(6, "F2", "Hipertrofia"),
            PhaseBand(7, "DL", "Deload"),
            PhaseBand(10, "F3", "Força-hipertrofia"),
        ),
    ),
    TrainingProgram(
        id = "ppl-6",
        name = "Empurrar / puxar / pernas",
        goal = "Hipertrofia",
        level = "Intermédio",
        daysPerWeek = 6,
        weeks = 8,
        sessionMinutes = 55,
        summary = "O split clássico de seis dias. Descansa ao domingo. Só faz sentido se a semana estiver mesmo livre.",
        days = listOf(
            day("PU1", "Empurrar A", "Segunda", listOf(bench, ohp, incline, lateral, pushdown)),
            day("PL1", "Puxar A", "Terça", listOf(pulldown, barRow, cableRow, curl, rearDelt)),
            day("PE1", "Pernas A", "Quarta", listOf(squat, rdl, legPress, legCurl, calf)),
            day("PU2", "Empurrar B", "Quinta", listOf(incline, bench, dbPress, lateral, pushdown)),
            day("PL2", "Puxar B", "Sexta", listOf(cableRow, dbRow, pulldown, curl, rearDelt)),
            day("PE2", "Pernas B", "Sábado", listOf(legPress, bulgarian, legExtension, legCurl, calf)),
        ),
        pattern = listOf(0, 1, 2, 3, 4, 5, -1),
        phases = hypertrophyPhases,
    ),
    TrainingProgram(
        id = "forca-5x5",
        name = "Força 5×5",
        goal = "Força",
        level = "Iniciante",
        daysPerWeek = 3,
        weeks = 12,
        sessionMinutes = 50,
        summary = "Agachamento, supino, remada, press militar e peso morto. Se fechas 5×5, sobe a barra na sessão seguinte.",
        days = listOf(
            day("A", "Treino A", "Segunda e sexta", listOf(squat, bench, barRow)),
            day("B", "Treino B", "Quarta", listOf(squat, ohp, deadlift)),
        ),
        pattern = listOf(0, -1, 1, -1, 0, -1, -1),
        altPattern = listOf(1, -1, 0, -1, 1, -1, -1),
        phases = listOf(
            PhaseBand(5, "F3", "Progressão linear"),
            PhaseBand(6, "DL", "Deload"),
            PhaseBand(11, "F3", "Progressão linear"),
            PhaseBand(12, "DL", "Deload"),
        ),
        linear = true,
    ),
    TrainingProgram(
        id = "semana-ocupada",
        name = "Semana ocupada",
        goal = "Músculo",
        level = "Iniciante",
        daysPerWeek = 2,
        weeks = 8,
        sessionMinutes = 45,
        summary = "Dois corpos inteiros curtos. Serve quando só há segunda e quinta.",
        days = listOf(
            day("A", "Corpo A", "Segunda", listOf(squat, bench, barRow, pushdown, deadBug)),
            day("B", "Corpo B", "Quinta", listOf(rdl, ohp, pulldown, bulgarian, calf)),
        ),
        pattern = listOf(0, -1, -1, 1, -1, -1, -1),
        phases = hypertrophyPhases,
    ),
)

fun programById(id: String): TrainingProgram = PROGRAMS.first { it.id == id }

/** What the card shows. The 12-week plan is 3 gym days plus Saturday zone 2. */
fun TrainingProgram.rhythm(): String = if (id == "corpo-12") "3 dias + cardio" else "$daysPerWeek dias"

fun phaseFor(program: TrainingProgram, week: Int): Phase {
    val band = program.phases.firstOrNull { week <= it.untilWeek } ?: program.phases.last()
    return Phase(band.key, band.name)
}

fun prescriptionFor(program: TrainingProgram, week: Int, exercise: PlanExercise, light: Boolean): Prescription {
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
