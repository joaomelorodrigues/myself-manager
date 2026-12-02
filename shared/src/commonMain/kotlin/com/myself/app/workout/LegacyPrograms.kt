package com.myself.app.workout

/*
 * Plans that left the library. Sessions saved with them still name these ids (planId, day), so
 * they stay here, hidden, to find each logged exercise's animation, steps and dose. An active plan
 * with one of these ids moves to the library plan of the same kind (migrateActive).
 *
 * The at-home ones live with their exercises in HomePrograms.kt (LEGACY_HOME_PROGRAMS).
 */

/** Every retired plan: the five gym plans, then the four at-home ones. */
val LEGACY_PROGRAMS: List<TrainingProgram> by lazy { LEGACY_GYM_PROGRAMS + LEGACY_HOME_PROGRAMS }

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

/** The five gym plans of the first library, as they were. */
internal val LEGACY_GYM_PROGRAMS: List<TrainingProgram> = listOf(
    TrainingProgram(
        id = FULL_BODY_PLAN_ID,
        name = "Corpo inteiro 12 semanas",
        goal = "Músculo",
        level = "Iniciante",
        daysPerWeek = 4,
        weeks = 12,
        sessionMinutes = 55,
        summary = "Três dias de corpo inteiro e um sábado de zona 2. Técnica primeiro, depois mais carga.",
        rhythmLabel = "3 dias + cardio",
        days = listOf(
            day("A", "Treino A", "Segunda", PLAN_DAYS.getValue(DayKey.A).exercises),
            day("B", "Treino B", "Quarta", PLAN_DAYS.getValue(DayKey.B).exercises),
            day("C", "Treino C", "Sexta", PLAN_DAYS.getValue(DayKey.C).exercises),
            ProgramDay("Z", "Zona 2", "Sábado", PLAN_DAYS.getValue(DayKey.Z).exercises, zone2 = true),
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
        id = "strength-5x5",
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
        id = "busy-week",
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
