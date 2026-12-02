package com.myself.app.workout

import com.myself.app.workout.Role.A
import com.myself.app.workout.Role.P
import com.myself.app.workout.Role.S

/*
 * The library's gym plan: twelve weeks, three full-body sessions of about an hour (Monday,
 * Wednesday, Friday) and an easy Saturday of zone-2 cardio.
 *
 * Each session opens with 5 min of easy cardio and a mobility drill, then two main lifts, two
 * secondary ones, two accessories and core, and closes with a stretch. Every week has a squat, a
 * hinge, single-leg work, a horizontal and a vertical push and pull, so each muscle group gets
 * about 10–15 hard sets. The main lifts stay all the way through, so loads can be compared week on
 * week; the accessories and some secondary lifts change with the phase.
 *
 * Exercise ids and GIFs are the exercises-dataset's. Lifts the first plans already used keep their
 * text (PLAN_DAYS); none of them points at another exercise as a swap any more.
 */

/** No more "Trocar exercício": the substitute is the exercise itself, so an id means one exercise. */
private fun PlanExercise.alone() = copy(substitute = sub(id, pt, name, equip, gif))

private fun PlanExercise.role(role: Role) = copy(role = role)

private fun firstPlan(id: String): PlanExercise =
    PLAN_DAYS.values.flatMap { it.exercises }.first { it.id == id }.alone()

private fun borrowed(id: String): PlanExercise = SHARED_MOVES.first { it.id == id }

private fun gym(
    id: String,
    pt: String,
    name: String,
    target: String,
    secondary: String,
    equip: String,
    role: Role,
    steps: List<String>,
    gif: String,
    repNote: String? = null,
    legs: Boolean = false,
    timed: Boolean = false,
) = ex(id, pt, name, target, secondary, equip, role, steps, gif, sub(id, pt, name, equip, gif), repNote, legs, timed)

// ---------------------------------------------------------------- Aquecimento e alongamentos

private val bikeWarmUp = gym("0798", "Bicicleta estática", "stationary bike walk", "Sistema cardiovascular", "quadríceps, isquiotibiais, gémeos", "Bicicleta", A,
    listOf("Ajusta o selim: a perna fica quase esticada com o pedal em baixo.", "Pedala a um ritmo fácil, costas direitas.", "Nos últimos minutos sobe um pouco a resistência.", "Deves conseguir falar frases completas."),
    "0798-a8VDgLw.gif").always("5 min", "3–4")

private val treadmill = firstPlan("3666")
private val walkWarmUp = treadmill.always("5 min", "3–4")
private val openHips = borrowed("1604").always("30 s por lado", "3")
private val walkOut = borrowed("1471").always("45 s", "3")
private val frogCoolDown = borrowed("2571").always("45 s", "2–3")
private val hamstringCoolDown = borrowed("1585").always("30 s por lado", "2–3")
private val latCoolDown = borrowed("1346").always("45 s", "2–3")

// ---------------------------------------------------------------- Pernas e anca

private val squat = firstPlan("0043").role(P)
private val legPress = firstPlan("0739").role(P)
private val hackSquat = gym("0743", "Hack squat", "sled hack squat", "Quadríceps", "glúteos, isquiotibiais, gémeos", "Máquina", P,
    listOf("Costas e ombros encostados à almofada, pés à largura dos ombros na plataforma.", "Desce a fletir joelhos e anca até as coxas ficarem paralelas.", "Joelhos na direção dos pés, calcanhares sempre apoiados.", "Empurra a plataforma pelos calcanhares, sem bloquear os joelhos."),
    "0743-Qa55kX1.gif", legs = true)
private val rdl = firstPlan("0085").role(P)
private val deadlift = gym("0032", "Peso morto com barra", "barbell deadlift", "Glúteos", "isquiotibiais, lombar, antebraços", "Barra", P,
    listOf("Pés à largura da anca, barra sobre o meio do pé.", "Peito alto, costas direitas, puxa a barra junto às pernas.", "No topo aperta os glúteos e desce pelo mesmo caminho."),
    "0032-ila4NZS.gif", legs = true)
private val lunge = gym("0336", "Afundo com halteres", "dumbbell lunge", "Glúteos", "quadríceps, isquiotibiais, gémeos", "Halteres", S,
    listOf("De pé, um halter em cada mão, pés à largura da anca.", "Dá um passo à frente e desce até o joelho de trás quase tocar no chão.", "Tronco direito, joelho da frente alinhado com o pé.", "Empurra pelo calcanhar da frente e volta; faz todas as reps e troca de perna."),
    "0336-RRWFUcw.gif", repNote = "por perna", legs = true)
private val bulgarian = firstPlan("0410").role(S)
private val lyingLegCurl = firstPlan("0586").role(S)
private val seatedLegCurl = gym("0599", "Leg curl sentado", "lever seated leg curl", "Isquiotibiais", "gémeos", "Máquina", S,
    listOf("Sentado, costas no encosto, o rolo logo acima dos tornozelos.", "Prende as coxas com o apoio de cima.", "Flete as pernas o mais que conseguires e aperta 1 s.", "Volta devagar até quase esticar."),
    "0599-Zg3XY7P.gif", legs = true)
private val standingCalf = firstPlan("0605").role(A)
private val legPressCalf = gym("1385", "Gémeos no leg press", "lever seated squat calf raise on leg press machine", "Gémeos", "sóleo, estabilizadores do tornozelo", "Máquina", A,
    listOf("No leg press, só a ponta dos pés na plataforma, joelhos quase esticados.", "Empurra a plataforma com a ponta dos pés o mais longe possível.", "Pausa 1 s e deixa os calcanhares descer devagar até alongar."),
    "1385-IeDEXTe.gif", legs = true)

// ---------------------------------------------------------------- Empurrar

private val bench = firstPlan("0025").role(P)
private val inclineDb = firstPlan("0314").role(P)
private val inclineMachine = gym("1299", "Supino inclinado na máquina", "lever incline chest press", "Peitorais", "ombros, tríceps", "Máquina", P,
    listOf("Ajusta o banco para as pegas ficarem à altura da parte de cima do peito.", "Costas no encosto, pés no chão.", "Empurra as pegas até esticar os braços, sem bloquear os cotovelos.", "Volta devagar até sentires o peito alongar."),
    "1299-jHAnWmT.gif")
private val seatedDbPress = firstPlan("0405").role(S)
private val machinePress = gym("0603", "Press de ombros na máquina", "lever shoulder press", "Deltoides", "tríceps, peitorais", "Máquina", S,
    listOf("Ajusta o banco para as pegas ficarem à altura dos ombros.", "Costas no encosto, core firme.", "Empurra para cima até quase esticar os braços.", "Desce devagar até aos ombros."),
    "0603-67n3r98.gif")
private val military = gym("1456", "Press militar com barra", "barbell standing close grip military press", "Deltoides", "tríceps, core", "Barra", S,
    listOf("De pé, barra na parte da frente dos ombros, pega à largura dos ombros.", "Empurra a barra por cima da cabeça sem arquear a lombar.", "Desce até ao queixo e repete."),
    "1456-wdRZISl.gif")
private val cableFly = gym("0188", "Crucifixo no cabo", "cable middle fly", "Peitorais", "ombros", "Cabo", A,
    listOf("Polias à altura do peito, uma pega em cada mão, um pé à frente do outro.", "Braços abertos com os cotovelos ligeiramente fletidos, tronco um pouco inclinado.", "Junta as mãos à frente do peito num arco largo e aperta 1 s.", "Abre devagar até sentires o peito alongar."),
    "0188-xLYSdtg.gif")
private val lateral = firstPlan("0334").role(A)
private val cableLateral = gym("0178", "Elevação lateral no cabo", "cable lateral raise", "Deltoides", "trapézios", "Cabo", A,
    listOf("Polia em baixo, pega na mão do lado de fora, de lado para a máquina.", "Sobe o braço para o lado até à altura do ombro, cotovelo ligeiramente fletido.", "Pausa e desce devagar, sem balançar o tronco.", "Faz todas as reps e troca de braço."),
    "0178-goJ6ezq.gif")
private val ropePushdown = firstPlan("0200").role(A)
private val barPushdown = gym("0201", "Extensão de tríceps com barra", "cable pushdown", "Tríceps", "antebraços", "Cabo", A,
    listOf("Barra direita na polia alta, pega por cima à largura dos ombros.", "Cotovelos colados ao corpo, joelhos ligeiramente fletidos.", "Empurra a barra para baixo até esticar os braços.", "Volta devagar sem mexer os braços."),
    "0201-3ZflifB.gif")
private val overheadExtension = gym("0194", "Extensão de tríceps acima da cabeça", "cable overhead triceps extension (rope attachment)", "Tríceps", "ombros", "Cabo", A,
    listOf("Corda na polia alta; de costas para a máquina, um pé à frente.", "Mãos acima da cabeça, cotovelos apontados para a frente e junto à cabeça.", "Estica os braços para a frente e para cima.", "Volta devagar até sentires o tríceps alongar."),
    "0194-2IxROQ1.gif")

// ---------------------------------------------------------------- Puxar

private val pulldown = firstPlan("0198").role(P)
private val assistedPullUp = gym("0017", "Elevações assistidas", "assisted pull-up", "Dorsais", "bíceps, antebraços", "Máquina", P,
    listOf("Escolhe a ajuda na máquina: menos peso de ajuda é mais difícil.", "Pega por cima, um pouco mais larga que os ombros, braços esticados.", "Puxa até o queixo passar as pegas, peito alto.", "Desce devagar até esticar os braços."),
    "0017-kiJ4Z2K.gif")
private val cableRow = firstPlan("0861").role(S)
private val machineRow = gym("1350", "Remada sentada na máquina", "lever seated row", "Costas (superior)", "bíceps, antebraços", "Máquina", S,
    listOf("Peito encostado à almofada, pés apoiados.", "Pega nas pegas com os braços esticados.", "Puxa até às costelas e junta as omoplatas.", "Pausa e volta devagar."),
    "1350-7I6LNUG.gif")
private val barbellRow = gym("0027", "Remada curvada com barra", "barbell bent over row", "Costas (superior)", "bíceps, antebraços", "Barra", S,
    listOf("Inclina pela anca, costas direitas, barra junto às pernas.", "Puxa a barra ao peito a juntar as omoplatas.", "Desce devagar sem arredondar a lombar."),
    "0027-eZyBC3j.gif")
private val dbRow = firstPlan("0293").role(S)
private val inclineRow = gym("0327", "Remada inclinada com halteres", "dumbbell incline row", "Costas (superior)", "bíceps, ombros", "Halteres", S,
    listOf("Banco a 30–45°, peito apoiado no encosto, um halter em cada mão.", "Braços esticados para baixo, pés firmes no chão.", "Puxa os halteres para as costelas e junta as omoplatas.", "Pausa e desce devagar."),
    "0327-7vG5o25.gif")
private val ropeRearDelt = firstPlan("0203").role(A)
private val rearRaise = gym("2292", "Elevação posterior com halteres", "dumbbell rear delt raise", "Deltoides", "trapézio, romboides", "Halteres", A,
    listOf("Inclina o tronco pela anca, costas direitas, joelhos ligeiramente fletidos.", "Halteres por baixo dos ombros, palmas viradas uma para a outra.", "Abre os braços para os lados até à altura dos ombros.", "Desce devagar, sem balançar."),
    "2292-mu5Guxt.gif")
private val curl = firstPlan("0294").role(A)
private val inclineCurl = gym("0315", "Curl inclinado", "dumbbell incline biceps curl", "Bíceps", "antebraços", "Halteres", A,
    listOf("Sentado num banco inclinado a 45–60°, braços pendurados, palmas para a frente.", "Sobe os halteres sem mexer os cotovelos.", "Aperta em cima.", "Desce devagar até esticar os braços."),
    "0315-F3xgbjF.gif")
private val hammerCurl = gym("0313", "Curl martelo", "dumbbell hammer curl", "Bíceps", "antebraços", "Halteres", A,
    listOf("De pé, um halter em cada mão, palmas viradas para o corpo.", "Cotovelos junto ao tronco.", "Sobe os halteres sem rodar os pulsos.", "Desce devagar."),
    "0313-slDvUAU.gif")

// ---------------------------------------------------------------- Core e transporte

private val deadBug = firstPlan("0276").role(A)
private val hangingLegRaise = firstPlan("0472").role(A)
private val cableCrunch = gym("0175", "Crunch ajoelhado no cabo", "cable kneeling crunch", "Abdominais", "oblíquos", "Cabo", A,
    listOf("Corda na polia alta; ajoelha-te de frente para a máquina.", "Mãos com a corda junto à cabeça, anca parada.", "Enrola o tronco para baixo, a levar os cotovelos às coxas.", "Volta devagar."),
    "0175-WW95auq.gif")
private val weightedPlank = gym("2135", "Prancha com peso", "weighted front plank", "Abdominais", "ombros, lombar", "Peso", A,
    listOf("Antebraços no chão, cotovelos debaixo dos ombros.", "Pede ajuda para pousar um disco nas costas, ou faz sem peso.", "Corpo em linha reta da cabeça aos calcanhares, glúteos apertados.", "Respira e mantém o tempo indicado."),
    "2135-VBAWRPG.gif", timed = true)
private val farmerWalk = gym("2133", "Passeio do agricultor", "farmers walk", "Antebraços", "trapézios, core, quadríceps, gémeos", "Halteres", A,
    listOf("Um halter pesado em cada mão, braços ao lado do corpo.", "Ombros para trás e para baixo, peito alto, abdominais firmes.", "Caminha com passos curtos e controlados durante o tempo indicado.", "No fim, para e pousa os halteres dobrando as pernas."),
    "2133-qPEzJjA.gif", legs = true, timed = true)

// ---------------------------------------------------------------- Zona 2

private val walkZone2Short = treadmill.always("30 min", "3–4")
private val bikeZone2 = bikeWarmUp.always("35 min", "3–4")
private val walkZone2Long = treadmill.always("40 min", "3–4")

// ---------------------------------------------------------------- Doses

private fun rx(sets: Int, reps: String, rpe: String, rest: String) = Prescription(sets, reps, rpe, rest)

/** Doses by phase and role. Timed work (plank, carry) uses the same sets in seconds. */
private val GYM_DOSING = Dosing(
    reps = mapOf(
        "B" to mapOf(P to rx(3, "8–10", "6–7", "2 min"), S to rx(3, "10–12", "7", "90 s"), A to rx(3, "12–15", "7", "60 s")),
        "H" to mapOf(P to rx(4, "8–10", "7–8", "2 min"), S to rx(3, "10–12", "8", "90 s"), A to rx(3, "12–15", "8–9", "45 s")),
        "D" to mapOf(P to rx(2, "8", "6", "2 min"), S to rx(2, "10", "6", "90 s"), A to rx(2, "12", "6", "60 s")),
        "F" to mapOf(P to rx(4, "4–6", "8", "2–3 min"), S to rx(3, "6–8", "8", "2 min"), A to rx(2, "8–12", "8–9", "60 s")),
        "T" to mapOf(P to rx(3, "3–5", "8–9", "3 min"), S to rx(2, "6–8", "7–8", "2 min"), A to rx(2, "10–12", "7", "60 s")),
    ),
    timed = mapOf(
        "B" to mapOf(P to rx(3, "30 s", "7", "60 s"), S to rx(3, "30 s", "7", "60 s"), A to rx(3, "30 s", "7", "45 s")),
        "H" to mapOf(P to rx(3, "40 s", "8", "60 s"), S to rx(3, "40 s", "8", "60 s"), A to rx(3, "40 s", "8", "45 s")),
        "D" to mapOf(P to rx(2, "30 s", "6", "60 s"), S to rx(2, "30 s", "6", "60 s"), A to rx(2, "30 s", "6", "45 s")),
        "F" to mapOf(P to rx(2, "45 s", "8", "60 s"), S to rx(2, "45 s", "8", "60 s"), A to rx(2, "45 s", "8", "60 s")),
        "T" to mapOf(P to rx(2, "45 s", "8", "60 s"), S to rx(2, "45 s", "8", "60 s"), A to rx(2, "45 s", "8", "60 s")),
    ),
)

private fun day(id: String, label: String, weekday: String, vararg stages: List<PlanExercise>, zone2: Boolean = false) =
    ProgramDay(id, label, weekday, stages.first(), stages.drop(1), zone2 = zone2)

internal val GYM_PLAN = TrainingProgram(
    id = GYM_PLAN_ID,
    name = "Corpo inteiro no ginásio",
    goal = "Músculo, força e condição",
    level = "Iniciante a intermédio",
    daysPerWeek = 4,
    weeks = 12,
    sessionMinutes = 60,
    summary = "Três treinos de corpo inteiro de cerca de 1 h e um sábado de zona 2.",
    recommended = true,
    reason = "Mantém os teus dias: segunda, quarta e sexta, e cardio ao sábado.",
    rhythmLabel = "3 dias + cardio",
    days = listOf(
        day(
            "GA", "Treino A", "Segunda",
            listOf(bikeWarmUp, openHips, squat, bench, cableRow, lyingLegCurl, lateral, ropePushdown, deadBug, frogCoolDown),
            listOf(bikeWarmUp, openHips, squat, bench, machineRow, lyingLegCurl, cableLateral, barPushdown, cableCrunch, frogCoolDown),
            listOf(bikeWarmUp, openHips, squat, bench, barbellRow, lyingLegCurl, lateral, overheadExtension, weightedPlank, frogCoolDown),
        ),
        day(
            "GB", "Treino B", "Quarta",
            listOf(walkWarmUp, walkOut, rdl, pulldown, seatedDbPress, lunge, ropeRearDelt, curl, hangingLegRaise, hamstringCoolDown),
            listOf(walkWarmUp, walkOut, rdl, pulldown, machinePress, bulgarian, rearRaise, inclineCurl, weightedPlank, hamstringCoolDown),
            listOf(walkWarmUp, walkOut, deadlift, assistedPullUp, military, bulgarian, ropeRearDelt, hammerCurl, hangingLegRaise, hamstringCoolDown),
        ),
        day(
            "GC", "Treino C", "Sexta",
            listOf(bikeWarmUp, openHips, legPress, inclineDb, dbRow, seatedLegCurl, standingCalf, cableFly, farmerWalk, latCoolDown),
            listOf(bikeWarmUp, openHips, hackSquat, inclineMachine, inclineRow, seatedLegCurl, legPressCalf, cableFly, farmerWalk, latCoolDown),
            listOf(bikeWarmUp, openHips, legPress, inclineDb, dbRow, seatedLegCurl, standingCalf, cableFly, farmerWalk, latCoolDown),
        ),
        day(
            "GZ", "Zona 2", "Sábado",
            listOf(walkZone2Short),
            listOf(bikeZone2),
            listOf(walkZone2Long),
            zone2 = true,
        ),
    ),
    pattern = listOf(0, -1, 1, -1, 2, 3, -1),
    phases = listOf(
        PhaseBand(
            3, "B", "Fase 1 · Base e técnica", stage = 0,
            about = "3 séries, esforço 6–7: para 3–4 repetições antes da falha. Aprende os movimentos e anota as cargas.",
        ),
        PhaseBand(
            7, "H", "Fase 2 · Hipertrofia", stage = 1,
            about = "4 séries nos exercícios principais, esforço 7–8. Quando fechas todas as séries no topo, sobe a carga.",
        ),
        PhaseBand(
            8, "D", "Deload", stage = 1,
            about = "Metade das séries, esforço 6. Os mesmos exercícios, com menos cansaço.",
        ),
        PhaseBand(
            11, "F", "Fase 3 · Força", stage = 2,
            about = "Peso morto, remada com barra e press militar. 4 × 4–6 nos principais, esforço 8, descansos de 2–3 min.",
        ),
        PhaseBand(
            12, "T", "Semana 12 · Testar", stage = 2,
            about = "3 × 3–5 nos principais: a última série é a mais pesada com boa técnica. Regista as cargas.",
        ),
    ),
    dosing = GYM_DOSING,
)
