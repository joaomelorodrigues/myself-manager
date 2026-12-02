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

const val WORKOUT_FOLDER = "/MyHealth/Treinos"

enum class DayKey { A, B, C, Z }

enum class Role { P, S, A }

/**
 * The exercise the old "Trocar exercício" action switched to. The app no longer offers the swap;
 * this stays so sessions saved with a swapped exercise still find their animation, rest and hints.
 */
data class Substitute(
    val id: String,
    val pt: String,
    val name: String,
    val equip: String,
    val gif: String,
)

data class PlanExercise(
    val id: String,
    val pt: String,
    val name: String,
    val target: String,
    val secondary: String,
    val equip: String,
    val role: Role,
    /** Overrides the phase rep range: "por perna", "8/lado", "8–12". */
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
     * The dose a plan of your own sets for this exercise ("Criar o meu plano"). Unlike [fixed], a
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
    "9 nov", "16 nov", "23 nov", "30 nov", "7 dez", "14 dez",
    "21 dez", "28 dez", "4 jan", "11 jan", "18 jan", "25 jan",
)

fun phaseOf(week: Int): Phase = when {
    week <= 4 -> Phase("F1", "Fase 1 · Base e técnica")
    week <= 7 -> Phase("F2", "Fase 2 · Hipertrofia")
    week == 8 -> Phase("DL", "Deload")
    week <= 11 -> Phase("F3", "Fase 3 · Força-hipertrofia")
    else -> Phase("W12", "Semana 12 · Consolidar e medir")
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
 * The phase dose fitted to one exercise: "por perna" and "por lado" go after the phase's reps or
 * seconds, any other note replaces them. The light day drops a set (never below two) and one RPE point.
 */
internal fun shapeDose(base: Prescription, exercise: PlanExercise, light: Boolean): Prescription {
    val reps = when (exercise.repNote) {
        "por perna", "por lado" -> "${base.reps} ${exercise.repNote}"
        null -> base.reps
        else -> exercise.repNote
    }
    val sets = if (light) maxOf(2, base.sets - 1) else base.sets
    val rpe = if (light) "${base.rpe} (−1)" else base.rpe
    return Prescription(sets, reps, rpe, base.rest)
}

/** Top of a rep range such as "8–10" or "8–10 por perna". Null for timed work ("30 min", "40 s"). */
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

internal fun sub(id: String, pt: String, name: String, equip: String, gif: String) =
    Substitute(id, pt, name, equip, gif)

internal fun ex(
    id: String,
    pt: String,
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
) = PlanExercise(id, pt, name, target, secondary, equip, role, repNote, steps, gif, substitute, legs, timed, fixed)

/**
 * The days of the first 12-week plan ("corpo-12"). That plan left the library; it stays here so
 * sessions saved with it keep their exercises, animations and doses (LegacyPrograms.kt).
 */
val PLAN_DAYS: Map<DayKey, PlanDay> = mapOf(
    DayKey.A to PlanDay(DayKey.A, "Treino A", "Segunda", listOf(
        ex("0043", "Agachamento com barra", "barbell full squat", "Glúteos", "quadríceps, isquiotibiais, gémeos, core", "Barra", Role.P,
            listOf("Barra nos trapézios, pés à largura dos ombros.", "Anca para trás e para baixo até coxas paralelas.", "Joelhos alinhados com os pés; sobe a empurrar pelos calcanhares."),
            "0043-qXTaZnJ.gif", sub("0739", "Leg press 45°", "sled 45° leg press", "Máquina", "0739-10Z2DXU.gif"), legs = true),
        ex("0025", "Supino com barra", "barbell bench press", "Peitorais", "tríceps, ombros", "Barra", Role.P,
            listOf("Deitado, pés no chão, pega um pouco mais larga que os ombros.", "Desce a barra devagar até ao peito, cotovelos junto ao corpo.", "Empurra até esticar os braços."),
            "0025-EIeI8Vf.gif", sub("0289", "Supino com halteres", "dumbbell bench press", "Halteres", "0289-SpYC0Kp.gif")),
        ex("0861", "Remada sentada no cabo", "cable seated row", "Costas (superior)", "bíceps, antebraços", "Cabo", Role.S,
            listOf("Sentado, joelhos ligeiramente fletidos, costas direitas.", "Puxa as pegas ao corpo a juntar as omoplatas.", "Pausa e volta devagar."),
            "0861-fUBheHs.gif", sub("1350", "Remada sentada na máquina", "lever seated row", "Máquina", "1350-7I6LNUG.gif")),
        ex("0334", "Elevação lateral", "dumbbell lateral raise", "Deltoides", "trapézios", "Halteres", Role.A,
            listOf("De pé, halteres ao lado do corpo, core firme.", "Sobe os braços para os lados até à altura dos ombros.", "Cotovelos ligeiramente fletidos; desce devagar."),
            "0334-DsgkuIt.gif", sub("0178", "Elevação lateral no cabo", "cable lateral raise", "Cabo", "0178-goJ6ezq.gif")),
        ex("0200", "Extensão de tríceps com corda", "cable pushdown (with rope attachment)", "Tríceps", "antebraços", "Cabo", Role.A,
            listOf("Corda na polia alta, cotovelos colados ao corpo.", "Empurra para baixo até esticar os braços.", "Volta devagar sem mexer os braços."),
            "0200-dU605di.gif", sub("0201", "Extensão de tríceps com barra", "cable pushdown", "Cabo", "0201-3ZflifB.gif")),
        ex("0276", "Dead bug", "dead bug", "Abdominais", "flexores da anca, lombar", "Peso corporal", Role.A,
            listOf("Costas no chão, braços para cima, anca e joelhos a 90°.", "Lombar colada ao chão.", "Estende braço e perna opostos, volta e alterna."),
            "0276-iny3m5y.gif", sub("2135", "Prancha com peso", "weighted front plank", "Peso", "2135-VBAWRPG.gif"), repNote = "8/lado"),
    )),
    DayKey.B to PlanDay(DayKey.B, "Treino B", "Quarta", listOf(
        ex("0085", "Peso morto romeno", "barbell romanian deadlift", "Glúteos", "isquiotibiais, lombar", "Barra", Role.P,
            listOf("De pé, barra junto às coxas, joelhos ligeiramente fletidos.", "Dobra pela anca com as costas direitas, barra junto às pernas.", "Ao sentir os isquiotibiais, empurra a anca para a frente e aperta os glúteos."),
            "0085-wQ2c4XD.gif", sub("1459", "Peso morto romeno com halteres", "dumbbell romanian deadlift", "Halteres", "1459-rR0LJzx.gif"), legs = true),
        ex("0198", "Puxada na polia", "cable pulldown", "Dorsais", "bíceps, antebraços", "Cabo", Role.P,
            listOf("Ajusta o apoio dos joelhos; pega um pouco mais larga que os ombros.", "Inclina ligeiramente para trás, core firme.", "Puxa a barra ao peito a juntar as omoplatas; sobe devagar."),
            "0198-RVwzP10.gif", sub("0017", "Elevações assistidas", "assisted pull-up", "Máquina", "0017-kiJ4Z2K.gif")),
        ex("0405", "Press de ombros sentado", "dumbbell seated shoulder press", "Deltoides", "tríceps, costas (superior)", "Halteres", Role.S,
            listOf("Sentado, halteres à altura dos ombros, palmas para a frente.", "Empurra para cima até esticar os braços.", "Desce devagar até aos ombros."),
            "0405-znQUdHY.gif", sub("0603", "Press de ombros na máquina", "lever shoulder press", "Máquina", "0603-67n3r98.gif")),
        ex("0410", "Agachamento búlgaro", "dumbbell single leg split squat", "Quadríceps", "glúteos, isquiotibiais, gémeos", "Halteres", Role.S,
            listOf("Pé de trás apoiado num banco, halteres nas mãos.", "Desce a fletir o joelho da frente até a coxa ficar paralela.", "Sobe pelo calcanhar da frente; troca de perna."),
            "0410-qx4fgX7.gif", sub("0336", "Afundo com halteres", "dumbbell lunge", "Halteres", "0336-RRWFUcw.gif"), repNote = "por perna", legs = true),
        ex("0294", "Curl de bíceps", "dumbbell biceps curl", "Bíceps", "antebraços", "Halteres", Role.A,
            listOf("De pé, braços esticados, palmas para a frente.", "Sobe os halteres sem mexer os braços.", "Aperta em cima e desce devagar."),
            "0294-NbVPDMW.gif", sub("0315", "Curl inclinado", "dumbbell incline biceps curl", "Halteres", "0315-F3xgbjF.gif")),
        ex("0472", "Elevação de pernas suspenso", "hanging leg raise", "Abdominais", "flexores da anca", "Peso corporal", Role.A,
            listOf("Suspenso na barra, braços esticados.", "Sobe as pernas esticadas até à horizontal (ou o que conseguires).", "Pausa e desce devagar, sem balanço."),
            "0472-I3tsCnC.gif", sub("0175", "Crunch ajoelhado no cabo", "cable kneeling crunch", "Cabo", "0175-WW95auq.gif"), repNote = "8–12"),
    )),
    DayKey.C to PlanDay(DayKey.C, "Treino C", "Sexta", listOf(
        ex("0739", "Leg press 45°", "sled 45° leg press", "Glúteos", "quadríceps, isquiotibiais, gémeos", "Máquina", Role.P,
            listOf("Costas no encosto, pés à largura dos ombros.", "Empurra a plataforma sem bloquear os joelhos.", "Desce devagar a fletir os joelhos."),
            "0739-10Z2DXU.gif", sub("0743", "Hack squat", "sled hack squat", "Máquina", "0743-Qa55kX1.gif"), legs = true),
        ex("0314", "Supino inclinado com halteres", "dumbbell incline bench press", "Peitorais", "ombros, tríceps", "Halteres", Role.S,
            listOf("Banco a 30–45°, costas apoiadas.", "Desce os halteres ao lado do peito.", "Empurra até esticar os braços."),
            "0314-ns0SIbU.gif", sub("1299", "Supino inclinado na máquina", "lever incline chest press", "Máquina", "1299-jHAnWmT.gif")),
        ex("0293", "Remada curvada com halteres", "dumbbell bent over row", "Costas (superior)", "bíceps, antebraços", "Halteres", Role.S,
            listOf("Inclina pela anca, costas direitas, joelhos fletidos.", "Puxa os halteres ao peito a juntar as omoplatas.", "Pausa e desce devagar."),
            "0293-BJ0Hz5L.gif", sub("0027", "Remada curvada com barra", "barbell bent over row", "Barra", "0027-eZyBC3j.gif")),
        ex("0586", "Leg curl deitado", "lever lying leg curl", "Isquiotibiais", "gémeos", "Máquina", Role.A,
            listOf("Deitado de barriga para baixo, calcanhares sob o rolo.", "Flete as pernas sem levantar a anca.", "Pausa e desce devagar."),
            "0586-17lJ1kr.gif", sub("0599", "Leg curl sentado", "lever seated leg curl", "Máquina", "0599-Zg3XY7P.gif"), legs = true),
        ex("0203", "Remada deltoide posterior com corda", "cable rear delt row (with rope)", "Deltoides", "trapézio, romboides, bíceps", "Cabo", Role.A,
            listOf("Corda na polia, pega com palmas viradas uma para a outra.", "Puxa a corda ao peito/cara com cotovelos altos.", "Junta as omoplatas e volta devagar."),
            "0203-wqNPGCg.gif", sub("2292", "Elevação posterior com halteres", "dumbbell rear delt raise", "Halteres", "2292-mu5Guxt.gif")),
        ex("0605", "Gémeos em pé na máquina", "lever standing calf raise", "Gémeos", "sóleo, estabilizadores do tornozelo", "Máquina", Role.A,
            listOf("Ombros sob as almofadas, pés à largura dos ombros.", "Sobe os calcanhares o mais alto possível.", "Pausa e desce devagar até alongar."),
            "0605-ykUOVze.gif", sub("1385", "Gémeos no leg press", "lever seated squat calf raise on leg press machine", "Máquina", "1385-IeDEXTe.gif"), legs = true),
    )),
    DayKey.Z to PlanDay(DayKey.Z, "Zona 2", "Sábado", listOf(
        ex("3666", "Caminhada em passadeira inclinada", "walking on incline treadmill", "Sistema cardiovascular", "quadríceps, isquiotibiais, gémeos", "Passadeira", Role.A,
            listOf("Inclinação 6–10%, ritmo em que consegues falar frases completas.", "Costas direitas, sem te agarrares às barras.", "Últimos 3 min: baixa inclinação e velocidade."),
            "3666-rjiM4L3.gif", sub("0798", "Bicicleta estática", "stationary bike walk", "Bicicleta", "0798-a8VDgLw.gif")),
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

fun sessionFileName(date: LocalDate, day: DayKey): String = "treino_${date}_${day.name}.json"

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
        return WeightHint(kg, null, "Mantém ${formatKg(kg)} kg e soma reps.")
    }
    val add = if (exercise.legs) 5.0 else 2.5
    val next = kg + add
    return WeightHint(kg, add, "Sobe para ${formatKg(next)} kg (+${formatKg(add)}).")
}

fun formatKg(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else value.toString().replace('.', ',')

data class Readiness(
    val sleepHours: Double?,
    val hrvMs: Double?,
    val restingHr: Int?,
) {
    val signals: List<String> = buildList {
        if (sleepHours != null && sleepHours < 6.0) add("Sono abaixo de 6 h")
        if (hrvMs != null && hrvMs < 55.0) add("HRV abaixo de 55 ms")
        if (restingHr != null && restingHr >= 55) add("FC em repouso ≥ 55 bpm")
    }
    val suggestLight: Boolean get() = signals.size == 1
    val suggestWalk: Boolean get() = signals.size >= 2
}
