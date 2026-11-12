package com.myself.app.treino

import com.myself.app.treino.Role.A
import com.myself.app.treino.Role.P
import com.myself.app.treino.Role.S

/*
 * Training at home without machines: the body's weight and, at most, a chair, a wall, a step
 * or a towel. Exercises and animations come from the same exercises-dataset as the gym plan
 * (ids are the dataset ids, GIFs keep the dataset file names).
 *
 * HOME_PLAN is the library's home plan. Its later phases swap exercises for harder versions
 * (ProgramDay.stages), so the shape of each day stays and the moves get harder. Saved sessions
 * find their exercise in any phase of the day (allExercises).
 *
 * The four earlier at-home plans are kept at the end (LEGACY_HOME_PROGRAMS), hidden from the
 * library, for the sessions saved with them.
 */

private const val CORPO = "Peso corporal"
private const val CADEIRA = "Cadeira"
private const val PAREDE = "Parede"
private const val TOALHA = "Toalha"
private const val DEGRAU = "Degrau"

/** An at-home exercise. The old swap does not exist for these, so the substitute is the exercise itself. */
private fun home(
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

private fun PlanExercise.role(role: Role) = copy(role = role)
private fun PlanExercise.note(note: String?) = copy(repNote = note)

/** The same exercise against the clock, for interval blocks. [note] is "por lado" for one side at a time. */
private fun PlanExercise.clock(note: String? = null) = copy(timed = true, repNote = note)

private fun day(id: String, label: String, weekday: String, vararg stages: List<PlanExercise>) =
    ProgramDay(id, label, weekday, stages.first(), stages.drop(1))

// ---------------------------------------------------------------- Empurrar

private val pushUp = home("0662", "Flexão", "push-up", "Peitorais", "tríceps, ombros, core", CORPO, P,
    listOf("Mãos no chão um pouco mais afastadas que os ombros, pernas esticadas.", "Corpo em linha reta da cabeça aos calcanhares; aperta abdominais e glúteos.", "Desce até o peito quase tocar no chão, cotovelos a 45° do corpo.", "Empurra o chão até esticar os braços."),
    "0662-I4hDWkc.gif")

private val kneePushUp = home("3211", "Flexão de joelhos", "kneeling push-up (male)", "Peitorais", "tríceps, ombros", CORPO, P,
    listOf("Joelhos no chão, mãos um pouco mais afastadas que os ombros.", "Linha reta dos joelhos à cabeça, sem dobrar a anca.", "Desce o peito até perto do chão, cotovelos a 45°.", "Empurra até esticar os braços."),
    "3211-ZOuKWir.gif")

private val inclinePushUp = home("0493", "Flexão inclinada", "incline push-up", "Peitorais", "tríceps, ombros", "Cadeira ou banco", P,
    listOf("Mãos na beira de um banco ou de uma cadeira firme, encostada à parede.", "Pés para trás até o corpo ficar em linha reta.", "Desce o peito até à beira, cotovelos a 45°.", "Empurra até esticar os braços."),
    "0493-B1EVP9F.gif")

private val declinePushUp = home("0279", "Flexão declinada", "decline push-up", "Peitorais", "ombros, tríceps", CADEIRA, P,
    listOf("Pés em cima de uma cadeira ou do sofá, mãos no chão à largura dos ombros.", "Corpo em linha reta, sem deixar a anca cair.", "Desce até o peito quase tocar no chão.", "Empurra até esticar os braços."),
    "0279-i5cEhka.gif")

private val widePushUp = home("1311", "Flexão de mãos afastadas", "wide hand push up", "Peitorais", "ombros, tríceps", CORPO, P,
    listOf("Mãos bem mais afastadas que os ombros, dedos para a frente.", "Corpo em linha reta da cabeça aos pés.", "Desce o peito devagar até perto do chão.", "Empurra até esticar os braços."),
    "1311-JmMVpR3.gif")

private val closePushUp = home("0259", "Flexão fechada", "close-grip push-up", "Tríceps", "peitorais, ombros", CORPO, S,
    listOf("Mãos debaixo dos ombros, mais juntas do que na flexão normal.", "Corpo em linha reta, abdominais firmes.", "Desce com os cotovelos colados ao corpo.", "Empurra até esticar os braços."),
    "0259-x6KpKpq.gif")

private val closeKneePushUp = home("2398", "Flexão fechada de joelhos", "close-grip push-up (on knees)", "Tríceps", "peitorais, ombros", CORPO, S,
    listOf("Joelhos no chão, mãos debaixo dos ombros.", "Linha reta dos joelhos à cabeça.", "Desce com os cotovelos colados ao corpo.", "Empurra até esticar os braços."),
    "2398-v3vLFW0.gif")

private val diamondPushUp = home("0283", "Flexão diamante", "diamond push-up", "Tríceps", "peitorais, ombros", CORPO, S,
    listOf("Mãos juntas debaixo do peito, polegares e indicadores a formar um losango.", "Pernas esticadas, corpo em linha reta.", "Desce o peito até às mãos com os cotovelos junto ao corpo.", "Empurra até esticar os braços."),
    "0283-soIB2rj.gif")

private val shoulderTapPushUp = home("0699", "Flexão com toque no ombro", "shoulder tap push-up", "Peitorais", "tríceps, ombros, core", CORPO, P,
    listOf("Faz uma flexão completa.", "Lá em cima, toca com uma mão no ombro oposto sem rodar a anca.", "Volta a pousar a mão e faz a flexão seguinte.", "Alterna a mão a cada repetição."),
    "0699-qEse6fe.gif")

private val archerPushUp = home("3294", "Flexão arqueiro", "archer push up", "Peitorais", "tríceps, ombros, core", CORPO, P,
    listOf("Mãos muito afastadas, dedos ligeiramente para fora.", "Desce para um lado, a fletir esse braço; o outro fica esticado.", "Empurra de volta ao centro.", "Faz todas as reps de um lado e troca."),
    "3294-A9qxk2F.gif", repNote = "por lado")

private val clockPushUp = home("0258", "Flexão em relógio", "clock push-up", "Peitorais", "ombros, tríceps, core", CORPO, P,
    listOf("Começa em posição de flexão.", "Faz uma flexão e desloca as mãos um passo para o lado, pés no mesmo sítio.", "Repete, a dar a volta como os ponteiros de um relógio.", "A meio, muda de sentido."),
    "0258-CMAxnsG.gif")

private val hinduPushUp = home("3217", "Flexão hindu", "modified hindu push-up (male)", "Peitorais", "ombros, tríceps, lombar", CORPO, S,
    listOf("Começa em V invertido: mãos e pés no chão, anca bem alta.", "Dobra os cotovelos e leva o peito para a frente, rente ao chão.", "Acaba com os braços esticados e o peito aberto.", "Empurra a anca para trás e volta ao V invertido."),
    "3217-epOSYUZ.gif")

private val pikeCobra = home("3662", "Flexão pike para cobra", "pike-to-cobra push-up", "Deltoides", "peitorais, tríceps, core", CORPO, S,
    listOf("Começa em V invertido, mãos à largura dos ombros.", "Dobra os cotovelos e desce a cabeça para a frente das mãos.", "Estica os braços e abre o peito, anca perto do chão.", "Empurra a anca para cima e volta ao V."),
    "3662-XPUDTt7.gif")

private val pushUpPlus = home("3145", "Flexão plus", "push-up plus", "Serrátil anterior", "peitorais, ombros", CORPO, A,
    listOf("Faz uma flexão normal.", "Lá em cima, empurra o chão mais um pouco e afasta as omoplatas.", "As costas arredondam ligeiramente entre os ombros.", "Volta à posição de partida e repete."),
    "3145-pvBMLHA.gif")

private val scapPushUp = home("3021", "Flexão escapular", "scapula push-up", "Serrátil anterior", "trapézio, ombros", CORPO, A,
    listOf("Posição de flexão, braços esticados.", "Sem dobrar os cotovelos, deixa o peito descer entre os ombros e junta as omoplatas.", "Empurra o chão e afasta as omoplatas.", "Movimento curto e controlado."),
    "3021-jV65tKx.gif")

private val pushUpSidePlank = home("0664", "Flexão com prancha lateral", "push-up to side plank", "Peitorais", "oblíquos, ombros, tríceps", CORPO, S,
    listOf("Faz uma flexão completa.", "Lá em cima, roda o corpo para um lado e leva o braço ao teto.", "Pés empilhados, anca alta.", "Volta à flexão e repete para o outro lado."),
    "0664-KhHJ338.gif")

private val sidePushUp = home("0717", "Flexão lateral deitado", "side push-up", "Tríceps", "ombros, peitorais", CORPO, S,
    listOf("Deita-te de lado, joelhos ligeiramente fletidos.", "Mão de cima no chão, à frente do peito; o outro braço abraça a cintura.", "Empurra o chão com a mão de cima e levanta o tronco.", "Desce devagar; faz todas as reps e troca de lado."),
    "0717-wpbD28t.gif", repNote = "por lado")

private val isoWipers = home("0500", "Flexão de lado a lado", "isometric wipers", "Peitorais", "tríceps, ombros, core", CORPO, A,
    listOf("Posição de flexão com as mãos bem afastadas.", "Desce e leva o peito para perto de uma das mãos.", "Sem subir, desliza o peito para a outra mão.", "Sobe no fim; cada passagem conta uma vez."),
    "0500-11wrviz.gif", repNote = "6/lado")

private val plyoPushUp = home("1306", "Flexão pliométrica", "plyo push up", "Peitorais", "tríceps, ombros", CORPO, S,
    listOf("Posição de flexão, corpo em linha reta.", "Desce e empurra o chão com força, até as mãos saírem do chão.", "Aterra com os cotovelos ligeiramente fletidos.", "Encadeia logo a seguinte; com joelhos no chão é mais fácil."),
    "1306-Snj1wSv.gif")

private val spiderPushUp = home("0778", "Flexão homem-aranha", "spider crawl push up", "Peitorais", "oblíquos, ombros, tríceps", CORPO, S,
    listOf("Posição de flexão.", "Ao descer, leva um joelho ao cotovelo do mesmo lado.", "Empurra para cima e volta a pôr o pé atrás.", "Alterna as pernas a cada repetição."),
    "0778-P9GFBME.gif")

private val floorDips = home("0815", "Fundos no chão", "triceps dips floor", "Tríceps", "ombros, peitorais", CORPO, S,
    listOf("Senta-te no chão, joelhos fletidos, mãos atrás da anca com os dedos para a frente.", "Levanta a anca do chão.", "Dobra os cotovelos para trás e desce até quase tocar no chão.", "Estica os braços para subir."),
    "0815-7aVz15j.gif")

private val chairDips = home("0129", "Fundos na cadeira", "bench dip (knees bent)", "Tríceps", "peitorais, ombros", CADEIRA, S,
    listOf("Mãos na beira de uma cadeira firme, encostada à parede, dedos para a frente.", "Joelhos fletidos a 90°, pés no chão, anca fora da cadeira.", "Dobra os cotovelos para trás e desce até os braços ficarem paralelos ao chão.", "Estica os braços para subir."),
    "0129-RrLske5.gif")

private val chairDipsStraight = home("1399", "Fundos com pernas esticadas", "bench dip on floor", "Tríceps", "peitorais, ombros", CADEIRA, S,
    listOf("Mãos na beira de uma cadeira firme, encostada à parede.", "Pernas esticadas à frente, calcanhares no chão.", "Desce até os braços ficarem paralelos ao chão, costas junto à cadeira.", "Estica os braços para subir."),
    "1399-9RT8oQW.gif")

private val kneelingTriceps = home("1771", "Extensão de tríceps de joelhos", "bodyweight kneeling triceps extension", "Tríceps", "ombros, peitorais", CORPO, S,
    listOf("De joelhos, mãos no chão à frente dos ombros.", "Desce até os antebraços tocarem no chão, cotovelos para trás.", "Empurra o chão com as palmas até esticar os braços.", "Anca e tronco estáveis durante todo o movimento."),
    "1771-s0HKO2I.gif")

private val plankUpDown = home("1467", "Prancha sobe e desce", "push-up on lower arms", "Tríceps", "ombros, abdominais", CORPO, A,
    listOf("Começa em prancha alta, mãos debaixo dos ombros.", "Desce um antebraço de cada vez até à prancha de antebraços.", "Sobe uma mão de cada vez até voltares à prancha alta.", "Anca estável; alterna o braço que começa."),
    "1467-4Jt8QsQ.gif")

// ---------------------------------------------------------------- Puxar e costas

private val towelRow = home("3165", "Remada com toalha", "bodyweight standing row (with towel)", "Costas (superior)", "bíceps, ombros", TOALHA, S,
    listOf("Passa uma toalha à volta de um apoio fixo e firme, como um corrimão ou um poste.", "Agarra as pontas, pés perto do apoio, e inclina o corpo para trás com os braços esticados.", "Puxa o peito até às mãos e junta as omoplatas.", "Volta devagar até esticar os braços."),
    "3165-uTv34oq.gif")

private val towelRowOneArm = home("3161", "Remada com toalha a um braço", "bodyweight standing one arm row (with towel)", "Costas (superior)", "bíceps, antebraços, core", TOALHA, S,
    listOf("Toalha à volta de um apoio fixo e firme; agarra as duas pontas com uma mão.", "Pés perto do apoio, inclina-te para trás com o braço esticado.", "Puxa o corpo para a mão, cotovelo junto ao tronco.", "Volta devagar; faz todas as reps e troca de braço."),
    "3161-O4oIqQD.gif", repNote = "por lado")

private val towelSquatRow = home("3167", "Remada agachada com toalha", "bodyweight squatting row (with towel)", "Costas (superior)", "bíceps, ombros, quadríceps", TOALHA, S,
    listOf("Toalha à volta de um apoio fixo e firme, à altura da anca.", "Agarra as pontas e senta-te para trás num agachamento, braços esticados.", "Puxa o peito até às mãos e junta as omoplatas.", "Volta devagar até esticar os braços."),
    "3167-BReCuOn.gif")

private val backExtension = home("1352", "Extensão lombar no chão", "lower back curl", "Lombar", "glúteos, isquiotibiais", CORPO, S,
    listOf("Deita-te de barriga para baixo, pernas esticadas, braços ao lado do corpo.", "Aperta os glúteos e levanta o peito do chão, olhar para o chão.", "Pausa 1 s em cima.", "Desce devagar."),
    "1352-ANbbry2.gif")

private val swimmer = home("3433", "Nadador", "swimmer kicks v. 2 (male)", "Lombar", "glúteos, ombros, isquiotibiais", CORPO, S,
    listOf("Deita-te de barriga para baixo, braços esticados à frente.", "Levanta peito, braços e pernas um pouco do chão.", "Bate pernas e braços alternados, curtos e rápidos, como a nadar.", "Pescoço comprido, olhar para o chão."),
    "3433-SP3hUez.gif", timed = true)

private val standingArcher = home("3669", "Arqueiro em pé", "standing archer", "Costas (superior)", "ombros, bíceps", CORPO, A,
    listOf("De pé, braços esticados à frente à altura dos ombros.", "Puxa um cotovelo para trás, como a esticar um arco, e roda o tronco para esse lado.", "Aperta a omoplata 1 s.", "Volta ao centro e alterna os lados."),
    "3669-JF8AkMX.gif", repNote = "10/lado")

// ---------------------------------------------------------------- Pernas

private val airSquat = home("3119", "Agachamento com braços à frente", "potty squat", "Quadríceps", "glúteos, isquiotibiais, core", CORPO, P,
    listOf("Pés à largura dos ombros, braços esticados à frente.", "Anca para trás e para baixo, como para te sentares.", "Desce até as coxas ficarem paralelas ao chão, peito alto.", "Sobe a empurrar o chão com o pé inteiro."),
    "3119-75Bgtjy.gif", legs = true)

private val overheadSquat = home("1685", "Agachamento com braços acima", "squat to overhead reach", "Quadríceps", "glúteos, ombros, core", CORPO, P,
    listOf("Pés à largura dos ombros.", "Agacha até as coxas ficarem paralelas, mãos à frente do peito.", "Ao subir, estica os braços acima da cabeça.", "Desce de novo com o peito alto."),
    "1685-QChZi3x.gif", legs = true)

private val overheadSquatTwist = home("1686", "Agachamento com rotação", "squat to overhead reach with twist", "Quadríceps", "glúteos, oblíquos, ombros", CORPO, P,
    listOf("Pés à largura dos ombros.", "Agacha até as coxas ficarem paralelas.", "Ao subir, estica os braços acima da cabeça e roda o tronco para um lado.", "Alterna o lado da rotação."),
    "1686-5BZHW9s.gif", legs = true)

private val curtsySquat = home("3769", "Agachamento cruzado", "curtsey squat", "Glúteos", "quadríceps, adutores", CORPO, S,
    listOf("De pé, mãos na anca ou à frente do peito.", "Leva uma perna para trás e para o lado, a cruzar atrás da outra.", "Desce até a coxa da frente ficar quase paralela ao chão.", "Sobe pela perna da frente e volta ao centro."),
    "3769-gUjqdei.gif", repNote = "por perna", legs = true)

private val splitSquat = home("2368", "Agachamento dividido", "split squats", "Quadríceps", "glúteos, isquiotibiais", CORPO, P,
    listOf("Um pé à frente e outro atrás, a um passo largo de distância.", "Desce a fletir os dois joelhos até o de trás quase tocar no chão.", "Tronco direito, joelho da frente alinhado com o pé.", "Sobe pelo calcanhar da frente; faz todas as reps e troca de perna."),
    "2368-9E25EOx.gif", repNote = "por perna", legs = true)

private val bulgarianSquat = home("3533", "Agachamento búlgaro na cadeira", "quads", "Quadríceps", "glúteos, isquiotibiais", CADEIRA, P,
    listOf("De costas para uma cadeira, pousa o peito de um pé no assento.", "Pé da frente a um passo largo da cadeira.", "Desce a fletir o joelho da frente até a coxa ficar paralela ao chão.", "Sobe pelo calcanhar da frente; troca de perna."),
    "3533-6YUfHPL.gif", repNote = "por perna", legs = true)

private val pistolSquat = home("1759", "Agachamento pistol", "single leg squat (pistol) male", "Glúteos", "quadríceps, core", CORPO, P,
    listOf("Apoiado numa perna, a outra esticada à frente; braços à frente.", "Desce devagar o mais fundo que conseguires, calcanhar no chão.", "Sobe pela perna de apoio sem pousar a outra.", "Se precisares, segura o encosto de uma cadeira; troca de perna."),
    "1759-nqs5HGV.gif", repNote = "por perna", legs = true)

private val forwardLunge = home("3470", "Afundo à frente", "forward lunge (male)", "Glúteos", "quadríceps, isquiotibiais", CORPO, P,
    listOf("De pé, pés à largura da anca.", "Dá um passo largo à frente e desce até os dois joelhos ficarem a 90°.", "Joelho de trás perto do chão, tronco direito.", "Empurra com o pé da frente e volta ao início; alterna as pernas."),
    "3470-kMzUs9Y.gif", repNote = "por perna", legs = true)

private val walkingLunge = home("1460", "Afundo a andar", "walking lunge", "Glúteos", "quadríceps, isquiotibiais", CORPO, S,
    listOf("Dá um passo largo à frente e desce até o joelho de trás quase tocar no chão.", "Empurra com a perna da frente e traz a de trás para o passo seguinte.", "Tronco direito, joelho alinhado com o pé.", "Num corredor, dá meia-volta no fim."),
    "1460-IZVHb27.gif", repNote = "por perna", legs = true)

private val lungeTwist = home("1688", "Afundo com rotação", "lunge with twist", "Glúteos", "quadríceps, oblíquos", CORPO, P,
    listOf("Dá um passo largo à frente e desce para o afundo.", "Lá em baixo, roda o tronco para o lado da perna da frente.", "Volta ao centro e sobe.", "Alterna as pernas."),
    "1688-K9VL0Jq.gif", repNote = "por perna", legs = true)

private val jumpLunge = home("3582", "Afundo com salto", "lunge with jump", "Glúteos", "quadríceps, gémeos", CORPO, S,
    listOf("Desce para um afundo, joelho de trás perto do chão.", "Salta para cima e leva o joelho de trás à frente, à altura da anca.", "Aterra suave e desce logo para o afundo seguinte.", "Faz todas as reps de um lado e troca."),
    "3582-PM1PZjg.gif", repNote = "por perna", legs = true)

private val kneeDriveLunge = home("3655", "Afundo com joelho alto", "walking high knees lunge", "Glúteos", "quadríceps, flexores da anca, core", CORPO, S,
    listOf("Dá um passo à frente e desce para o afundo.", "Ao subir, leva o joelho de trás à frente, à altura da anca.", "Pousa esse pé à frente e desce para o afundo seguinte.", "Tronco direito durante todo o movimento."),
    "3655-J9zIWig.gif", repNote = "por perna", legs = true)

private val gluteBridge = home("0668", "Ponte de glúteos", "rear decline bridge", "Glúteos", "isquiotibiais, lombar", CORPO, S,
    listOf("Deitado de costas, joelhos fletidos, pés no chão à largura da anca.", "Braços ao lado do corpo, palmas para baixo.", "Aperta os glúteos e sobe a anca até alinhar joelhos, anca e ombros.", "Pausa 1 s em cima e desce devagar."),
    "0668-UpAlold.gif", legs = true)

private val bridgeMarch = home("3561", "Ponte com marcha", "glute bridge march", "Glúteos", "isquiotibiais, abdominais", CORPO, S,
    listOf("Sobe para a ponte de glúteos e mantém a anca alta.", "Levanta um pé do chão e leva o joelho ao peito.", "Pousa e troca de perna, sem a anca descer nem rodar.", "Cada subida de perna conta uma repetição."),
    "3561-GibBPPg.gif", repNote = "8/lado", legs = true)

private val singleLegBridge = home("3645", "Ponte a uma perna", "single leg bridge with outstretched leg", "Glúteos", "isquiotibiais, core", CORPO, S,
    listOf("Deitado de costas, um pé no chão e a outra perna esticada no ar.", "Empurra o calcanhar de apoio e sobe a anca.", "Anca nivelada, sem rodar.", "Desce devagar; faz todas as reps e troca de perna."),
    "3645-rmEukuS.gif", repNote = "por perna", legs = true)

private val pelvicBridge = home("1422", "Ponte com retroversão da bacia", "pelvic tilt into bridge", "Glúteos", "isquiotibiais, abdominais", CORPO, S,
    listOf("Deitado de costas, joelhos fletidos, pés no chão.", "Cola a lombar ao chão, a rodar a bacia para trás.", "Continua a subir a anca, vértebra a vértebra, até à ponte.", "Desce pela mesma ordem."),
    "1422-D9qe7CM.gif", legs = true)

private val chairBridge = home("3523", "Ponte com pés na cadeira", "glute bridge two legs on bench (male)", "Glúteos", "isquiotibiais, core", CADEIRA, P,
    listOf("Deitado de costas, calcanhares em cima de uma cadeira ou do sofá.", "Braços ao lado do corpo.", "Empurra os calcanhares e sobe a anca até alinhar com joelhos e ombros.", "Pausa em cima e desce devagar."),
    "3523-aWedzZX.gif", legs = true)

private val twistBridge = home("1466", "Ponte com rotação", "twist hip lift", "Glúteos", "oblíquos, isquiotibiais", CORPO, P,
    listOf("Deitado de costas, joelhos fletidos, braços abertos no chão.", "Sobe a anca para a ponte.", "Lá em cima, roda a anca para um lado e volta ao centro.", "Desce e alterna o lado da rotação."),
    "1466-AX1kB0o.gif", repNote = "8/lado", legs = true)

private val calfRaise = home("1373", "Elevação de gémeos", "bodyweight standing calf raise", "Gémeos", "sóleo", CORPO, A,
    listOf("De pé, pés à largura da anca; uma mão na parede para equilibrar.", "Sobe os calcanhares o mais alto que conseguires.", "Pausa 1 s em cima.", "Desce devagar."),
    "1373-bJYHBIN.gif", legs = true)

private val singleCalf = home("1387", "Gémeos a uma perna", "one leg floor calf raise", "Gémeos", "sóleo, tornozelo", CORPO, A,
    listOf("Apoia-te numa perna, a outra dobrada atrás; mão na parede.", "Sobe o calcanhar o mais alto possível.", "Pausa e desce devagar.", "Faz todas as reps e troca de perna."),
    "1387-0jp9Rlz.gif", repNote = "por perna", legs = true)

private val stepCalf = home("1490", "Gémeos no degrau", "standing calf raise (on a staircase)", "Gémeos", "sóleo", DEGRAU, A,
    listOf("Pontas dos pés na beira de um degrau, calcanhares no ar.", "Agarra o corrimão para equilibrar.", "Desce os calcanhares abaixo do degrau e sobe o mais alto possível.", "Pausa em cima e desce devagar."),
    "1490-6HmFgmx.gif", legs = true)

private val donkeyCalf = home("0284", "Gémeos inclinado", "donkey calf raise", "Gémeos", "isquiotibiais", CADEIRA, A,
    listOf("Inclina o tronco à frente e apoia as mãos numa cadeira ou numa mesa.", "Pernas esticadas, pés à largura da anca.", "Sobe os calcanhares o mais alto possível.", "Pausa e desce devagar."),
    "0284-u5ESqzH.gif", legs = true)

private val wallSitMarch = home("0624", "Cadeira na parede com marcha", "march sit (wall)", "Quadríceps", "glúteos, isquiotibiais", PAREDE, A,
    listOf("Costas na parede, desce até os joelhos ficarem a 90°.", "Pés à largura da anca, debaixo dos joelhos.", "Levanta um pé do chão, pousa e troca, sem subir a anca.", "Mantém até acabar o tempo."),
    "0624-sVQCCeG.gif", legs = true, timed = true)

private val wallSitLeg = home("0555", "Cadeira na parede com perna esticada", "kick out sit", "Quadríceps", "glúteos, core", PAREDE, A,
    listOf("Costas na parede, joelhos a 90°, braços à frente.", "Estica uma perna à frente, à altura da anca.", "Pousa e estica a outra, sem subir a anca.", "Mantém até acabar o tempo."),
    "0555-v7p5bYl.gif", legs = true, timed = true)

private val sideLegRaise = home("0710", "Abdução de anca deitado", "side hip abduction", "Glúteos (médio)", "abdutores, oblíquos", CORPO, A,
    listOf("Deita-te de lado, apoiado no antebraço, pernas esticadas.", "Sobe a perna de cima até cerca de 45°, pé virado para a frente.", "Pausa e desce devagar, sem rodar a anca para trás.", "Faz todas as reps e troca de lado."),
    "0710-7WaDzyL.gif", repNote = "por lado", legs = true)

private val sideAdduction = home("3667", "Adução de anca deitado", "side lying hip adduction (male)", "Adutores", "core", CORPO, A,
    listOf("Deita-te de lado, apoiado no antebraço.", "Cruza a perna de cima e pousa o pé à frente da perna de baixo.", "Sobe a perna de baixo, esticada, o mais alto possível.", "Desce devagar; faz todas as reps e troca de lado."),
    "3667-c8f5cSY.gif", repNote = "por lado", legs = true)

private val standingAbduction = home("1427", "Abdução de perna em pé", "straight leg outer hip abductor", "Glúteos (médio)", "abdutores", CORPO, A,
    listOf("De pé, uma mão na parede ou numa cadeira.", "Leva a perna de fora para o lado, esticada, sem inclinar o tronco.", "Pausa e desce devagar.", "Faz todas as reps e troca de perna."),
    "1427-mQ1tBXn.gif", repNote = "por lado", legs = true)

private val copenhagen = home("1775", "Prancha Copenhaga", "side plank hip adduction", "Adutores", "oblíquos, glúteos", CADEIRA, A,
    listOf("De lado, antebraço no chão e o pé de cima apoiado numa cadeira ou no sofá.", "Sobe a anca até o corpo ficar em linha reta.", "Leva a perna de baixo até à cadeira, sem deixar a anca cair.", "Para facilitar, apoia o joelho em vez do pé; mantém e troca de lado."),
    "1775-VO2qeJg.gif", repNote = "por lado", legs = true, timed = true)

// ---------------------------------------------------------------- Core

private val deadBug = PLAN_DAYS.getValue(DayKey.A).exercises.first { it.id == "0276" }

private val crunch = home("0274", "Abdominal", "crunch floor", "Abdominais", "oblíquos", CORPO, A,
    listOf("Deitado de costas, joelhos fletidos, pés no chão.", "Mãos atrás da cabeça, cotovelos abertos, sem puxar o pescoço.", "Enrola o tronco até as omoplatas saírem do chão.", "Desce devagar."),
    "0274-TFqbd8t.gif")

private val crossCrunch = home("0262", "Abdominal cruzado", "cross body crunch", "Abdominais", "oblíquos", CORPO, A,
    listOf("Deitado de costas, um tornozelo pousado sobre o joelho oposto.", "Mãos atrás da cabeça.", "Sobe e leva o cotovelo contrário ao joelho de cima.", "Desce devagar; faz todas as reps e troca de lado."),
    "0262-rbu5UUb.gif", repNote = "10/lado")

private val curlUp = home("3016", "Curl-up", "curl-up", "Abdominais", "oblíquos", CORPO, S,
    listOf("Deitado de costas, uma perna fletida e a outra esticada.", "Mãos debaixo da lombar para manter a curva natural.", "Levanta só a cabeça e os ombros uns centímetros, sem dobrar o pescoço.", "Pausa 2 s e desce."),
    "3016-g2oKspu.gif")

private val reverseCrunch = home("0872", "Abdominal invertido", "reverse crunch", "Abdominais", "oblíquos, flexores da anca", CORPO, A,
    listOf("Deitado de costas, braços ao lado do corpo, joelhos fletidos no ar.", "Enrola a anca e leva os joelhos ao peito, a tirar a bacia do chão.", "Desce devagar até os pés quase tocarem no chão.", "Sem balanço."),
    "0872-nCU1Ekp.gif")

private val tuckCrunch = home("0871", "Abdominal fechado", "tuck crunch", "Abdominais", "flexores da anca", CORPO, A,
    listOf("Deitado de costas, joelhos ao peito e mãos atrás da cabeça.", "Sobe o tronco e aproxima os joelhos ao mesmo tempo.", "Desce devagar sem pousar os pés."),
    "0871-BMMolZ3.gif")

private val russianTwist = home("0687", "Torção russa", "russian twist", "Oblíquos", "abdominais, flexores da anca", CORPO, S,
    listOf("Sentado, joelhos fletidos, tronco inclinado para trás.", "Junta as mãos à frente do peito.", "Roda o tronco de um lado para o outro, a levar as mãos ao lado da anca.", "Para ser mais difícil, levanta os pés do chão."),
    "0687-XVDdcoj.gif", repNote = "10/lado")

private val bicycle = home("0003", "Bicicleta abdominal", "air bike", "Abdominais", "oblíquos", CORPO, A,
    listOf("Deitado de costas, mãos atrás da cabeça, pernas no ar.", "Leva um cotovelo ao joelho oposto enquanto esticas a outra perna.", "Troca de lado, como a pedalar.", "Lombar colada ao chão."),
    "0003-1ZFqTDN.gif", repNote = "10/lado")

private val heelTouch = home("0006", "Toque nos calcanhares", "alternate heel touchers", "Oblíquos", "abdominais", CORPO, A,
    listOf("Deitado de costas, joelhos fletidos, pés no chão um pouco afastados.", "Levanta os ombros do chão.", "Inclina o tronco para o lado e toca no calcanhar com a mão.", "Alterna os lados sem pousar os ombros."),
    "0006-qaZVsGk.gif", repNote = "10/lado")

private val hipRaise = home("0484", "Elevação da anca deitado", "hip raise (bent knee)", "Abdominais", "flexores da anca", CORPO, S,
    listOf("Deitado de costas, braços ao lado do corpo, pernas no ar com os joelhos fletidos.", "Empurra os pés para o teto e tira a anca do chão.", "Desce devagar, sem balanço."),
    "0484-196HJGw.gif")

private val kneeTuck = home("0138", "Joelhos ao peito deitado", "bottoms-up", "Abdominais", "flexores da anca", CORPO, S,
    listOf("Deitado de costas, pernas esticadas, braços ao lado do corpo.", "Dobra os joelhos e leva-os ao peito, a tirar a anca do chão.", "Estica as pernas sem as pousar."),
    "0138-CI6baTY.gif")

private val sitUp = home("0001", "Abdominal 3/4", "3/4 sit-up", "Abdominais", "flexores da anca, lombar", CORPO, S,
    listOf("Deitado de costas, joelhos fletidos, pés no chão.", "Mãos atrás da cabeça, cotovelos abertos.", "Sobe o tronco até cerca de 45°.", "Desce devagar."),
    "0001-2gPfomN.gif")

private val cocoon = home("0260", "Casulo", "cocoons", "Abdominais", "flexores da anca", CORPO, P,
    listOf("Deitado de costas, braços acima da cabeça e pernas esticadas.", "Leva os joelhos ao peito e os braços à volta deles, a levantar os ombros.", "Volta a esticar sem pousar pernas nem ombros."),
    "0260-SLKj2pX.gif")

private val vUp = home("0507", "Canivete", "jackknife sit-up", "Abdominais", "flexores da anca", CORPO, P,
    listOf("Deitado de costas, braços esticados acima da cabeça, pernas esticadas.", "Sobe tronco e pernas ao mesmo tempo e tenta tocar nos pés.", "Desce devagar sem bater no chão."),
    "0507-mbkgB44.gif")

private val elbowKnee = home("2312", "Cotovelo ao joelho", "lying elbow to knee", "Abdominais", "oblíquos", CORPO, S,
    listOf("Deitado de costas, joelhos fletidos, mãos atrás da cabeça.", "Sobe o tronco e leva um cotovelo ao joelho oposto.", "Desce devagar.", "Alterna os lados."),
    "2312-AQIhRjM.gif", repNote = "10/lado")

private val kneeTouchCrunch = home("3640", "Abdominal com toque nos joelhos", "knee touch crunch", "Abdominais", "oblíquos", CORPO, S,
    listOf("Deitado de costas, joelhos fletidos, mãos nas coxas.", "Enrola o tronco e desliza as mãos até aos joelhos.", "Pausa e desce devagar."),
    "3640-dTg95eZ.gif")

private val frogCrunch = home("2429", "Abdominal sapo", "frog crunch", "Abdominais", "adutores", CORPO, S,
    listOf("Deitado de costas, plantas dos pés juntas e joelhos abertos.", "Braços esticados à frente.", "Sobe o tronco e leva as mãos para lá dos pés.", "Desce devagar."),
    "2429-FFRP97T.gif")

private val obliqueCrunch = home("0635", "Abdominal oblíquo", "oblique crunches floor", "Oblíquos", "abdominais", CORPO, S,
    listOf("Deitado de costas, deixa os dois joelhos cair para um lado.", "Mãos atrás da cabeça, ombros virados para o teto.", "Sobe o tronco a direito, sem rodar.", "Desce devagar; faz todas as reps e troca de lado."),
    "0635-QUDd8WS.gif", repNote = "por lado")

private val crabToeTouch = home("1468", "Caranguejo com toque no pé", "crab twist toe touch", "Abdominais", "ombros, glúteos, oblíquos", CORPO, S,
    listOf("Sentado, mãos no chão atrás de ti, sobe a anca.", "Leva um pé ao alto e toca-lhe com a mão oposta.", "Pousa e troca de lado.", "Anca sempre levantada."),
    "1468-xgsGFVM.gif", repNote = "8/lado")

private val kneeTapPlank = home("3239", "Prancha com toque dos joelhos", "kneeling plank tap shoulder (male)", "Abdominais", "ombros, glúteos", CORPO, A,
    listOf("Prancha de antebraços, cotovelos debaixo dos ombros.", "Baixa os dois joelhos até tocarem no chão.", "Volta a subir para a prancha sem levantar a anca.", "Repete com calma até acabar o tempo."),
    "3239-h1ezqSu.gif", timed = true)

private val shoulderTap = home("3699", "Toque no ombro em prancha", "shoulder tap", "Abdominais", "ombros, oblíquos", CORPO, A,
    listOf("Prancha alta, mãos debaixo dos ombros, pés afastados.", "Toca com uma mão no ombro oposto sem rodar a anca.", "Pousa e troca de mão.", "Com os pés num degrau fica mais difícil."),
    "3699-yRpV5TC.gif", timed = true)

private val birdDogPlank = home("3665", "Prancha com braço e perna", "power point plank", "Abdominais", "ombros, glúteos, lombar", CORPO, A,
    listOf("Prancha alta, mãos debaixo dos ombros.", "Estica um braço à frente e a perna oposta atrás, ao mesmo tempo.", "Segura 2 s sem rodar a anca.", "Volta e troca de lado."),
    "3665-hCjGsRQ.gif", repNote = "6/lado")

private val plankTwist = home("0464", "Prancha com rotação", "front plank with twist", "Abdominais", "oblíquos, ombros", CORPO, A,
    listOf("Prancha de antebraços, corpo em linha reta.", "Roda o corpo para um lado e estica o braço de cima para o teto.", "Volta à prancha devagar.", "Alterna os lados."),
    "0464-CosupLu.gif", repNote = "6/lado")

private val buttUps = home("0870", "Prancha com subida da anca", "butt-ups", "Abdominais", "ombros", CORPO, A,
    listOf("Prancha de antebraços, corpo em linha reta.", "Sobe a anca o mais alto possível, em V invertido.", "Desce devagar até à prancha, sem deixar a anca cair."),
    "0870-qcNN2FN.gif")

private val reversePlank = home("3663", "Prancha invertida com perna", "reverse plank with leg lift", "Glúteos", "isquiotibiais, ombros, abdominais", CORPO, P,
    listOf("Sentado, pernas esticadas, mãos no chão atrás da anca.", "Sobe a anca até o corpo ficar em linha reta.", "Levanta uma perna esticada, pousa e troca.", "Ombros afastados das orelhas."),
    "3663-tFToB7l.gif", repNote = "6/lado")

private val sidePlank = home("0705", "Prancha lateral", "side bridge v. 2", "Oblíquos", "abdominais, glúteos", CORPO, A,
    listOf("De lado, cotovelo debaixo do ombro, pernas esticadas e empilhadas.", "Sobe a anca até o corpo ficar em linha reta.", "Para ser mais difícil, baixa e sobe a anca devagar.", "Mantém o tempo de um lado e troca."),
    "0705-RKjH6Lt.gif", repNote = "por lado", timed = true)

private val inclineSidePlank = home("3544", "Prancha lateral na cadeira", "bodyweight incline side plank", "Oblíquos", "abdominais, ombros", CADEIRA, A,
    listOf("Mão numa cadeira firme ou no sofá, braço esticado debaixo do ombro.", "Pés empilhados no chão, corpo de lado.", "Sobe a anca até alinhar com os ombros e os pés.", "Mantém o tempo de um lado e troca."),
    "3544-5VXmnV5.gif", repNote = "por lado", timed = true)

private val sidePlankAbduction = home("1774", "Prancha lateral com abdução", "side bridge hip abduction", "Glúteos (médio)", "oblíquos, abdutores", CORPO, A,
    listOf("Prancha lateral no antebraço, corpo em linha reta.", "Sobe a perna de cima, esticada.", "Desce devagar sem deixar cair a anca.", "Faz todas as reps e troca de lado."),
    "1774-WL4EmxJ.gif", repNote = "por lado")

private val crossClimber = home("2466", "Escalador cruzado", "bridge - mountain climber (cross body)", "Abdominais", "oblíquos, ombros", CORPO, A,
    listOf("Prancha alta, mãos debaixo dos ombros.", "Leva um joelho ao cotovelo oposto, por baixo do corpo.", "Volta e troca de perna.", "Anca baixa e estável."),
    "2466-9c6T1YX.gif", timed = true)

private val spineTwist = home("2329", "Torção da coluna sentado", "spine twist", "Oblíquos", "costas, abdominais", CORPO, A,
    listOf("Sentado, pernas esticadas e juntas, braços abertos à altura dos ombros.", "Cresce pela coluna.", "Roda o tronco para um lado enquanto expiras e volta ao centro.", "Alterna os lados devagar."),
    "2329-2jl9K55.gif", repNote = "6/lado")

// ---------------------------------------------------------------- Cardio

private val jumpingJacks = home("3220", "Polichinelos", "astride jumps (male)", "Sistema cardiovascular", "gémeos, ombros", CORPO, P,
    listOf("De pé, pés juntos, braços ao lado do corpo.", "Salta e abre as pernas enquanto levas os braços acima da cabeça.", "Salta de volta à posição inicial.", "Aterra suave na ponta dos pés."),
    "3220-f9lVSSI.gif", timed = true)

private val starJump = home("3223", "Salto em estrela", "star jump (male)", "Sistema cardiovascular", "quadríceps, glúteos, ombros", CORPO, P,
    listOf("Agacha um pouco com os braços junto ao corpo.", "Salta e abre braços e pernas em estrela.", "Junta tudo antes de aterrar.", "Aterra a fletir os joelhos e repete."),
    "3223-HtfCpfi.gif", timed = true)

private val squatJack = home("3224", "Salto em estrela agachado", "jack jump (male)", "Sistema cardiovascular", "quadríceps, glúteos, adutores", CORPO, P,
    listOf("Desce para um agachamento fundo, mãos à frente.", "Salta alto e abre as pernas no ar, a tentar tocar nos pés.", "Junta as pernas antes de aterrar.", "Aterra suave no agachamento e repete."),
    "3224-1g5bPpA.gif", timed = true)

private val halfSquatJump = home("3222", "Meio agachamento com salto", "semi squat jump (male)", "Sistema cardiovascular", "quadríceps, glúteos, gémeos", CORPO, P,
    listOf("Pés à largura da anca, desce para meio agachamento.", "Salta a esticar o corpo todo.", "Aterra suave e desce logo para o meio agachamento."),
    "3222-6FMU51h.gif", timed = true)

private val jumpSquat = home("0514", "Agachamento com salto", "jump squat", "Quadríceps", "glúteos, gémeos", CORPO, P,
    listOf("Agacha até as coxas ficarem paralelas, braços atrás.", "Salta o mais alto possível, a balançar os braços.", "Aterra suave com os joelhos fletidos e encadeia o próximo."),
    "0514-LIlE5Tn.gif", legs = true, timed = true)

private val deepSquatJump = home("3543", "Agachamento fundo com salto", "bodyweight drop jump squat", "Glúteos", "quadríceps, gémeos", CORPO, P,
    listOf("Desce para um agachamento fundo, mãos à frente.", "Salta para cima o mais alto possível.", "Aterra suave e volta logo ao agachamento fundo.", "Se os joelhos se queixarem, troca por agachamento sem salto."),
    "3543-wfotm7S.gif", legs = true)

private val skater = home("3361", "Saltos do patinador", "skater hops", "Sistema cardiovascular", "glúteos, quadríceps, gémeos", CORPO, S,
    listOf("Salta para o lado e aterra numa só perna.", "A outra perna cruza atrás, sem tocar no chão.", "Salta para o lado contrário e repete.", "Usa os braços para ganhar balanço."),
    "3361-zfNHMN9.gif", timed = true)

private val highKnees = home("3221", "Joelhos altos", "half knee bends (male)", "Sistema cardiovascular", "quadríceps, flexores da anca, gémeos", CORPO, S,
    listOf("Corre no lugar a subir os joelhos até à altura da anca.", "Braços a acompanhar o movimento.", "Aterra na ponta dos pés, tronco direito."),
    "3221-ia6kIIl.gif", timed = true)

private val wallHighKnees = home("3636", "Joelhos altos na parede", "high knee against wall", "Sistema cardiovascular", "quadríceps, flexores da anca", PAREDE, A,
    listOf("Mãos na parede, corpo inclinado para a frente.", "Leva um joelho ao peito e troca depressa, como a correr.", "Tronco firme, sem dobrar as costas."),
    "3636-ealLwvX.gif", timed = true)

private val scissorJumps = home("3219", "Saltos em tesoura", "scissor jumps (male)", "Sistema cardiovascular", "quadríceps, glúteos", CORPO, A,
    listOf("Um pé à frente e outro atrás, joelhos ligeiramente fletidos.", "Salta e troca as pernas no ar.", "Braços em oposição às pernas.", "Aterra suave e repete sem parar."),
    "3219-Eh2v5Iu.gif", timed = true)

private val quickFeet = home("3552", "Pés rápidos", "quick feet v. 2", "Sistema cardiovascular", "quadríceps, gémeos", CORPO, A,
    listOf("Meio agachamento, peso na ponta dos pés.", "Passos muito rápidos e curtos no lugar.", "Braços à frente, tronco ligeiramente inclinado."),
    "3552-mweqJin.gif", timed = true)

private val runInPlace = home("0685", "Corrida no lugar", "run", "Sistema cardiovascular", "quadríceps, isquiotibiais, gémeos", CORPO, A,
    listOf("Corre no lugar, calcanhares a subir em direção aos glúteos.", "Braços a 90°, a acompanhar.", "Ritmo que consigas manter até ao fim."),
    "0685-oLrKqDH.gif", timed = true)

private val skiStep = home("3671", "Passo de esquiador", "ski step", "Sistema cardiovascular", "glúteos, adutores", CORPO, A,
    listOf("De pé, mãos na anca, joelhos ligeiramente fletidos.", "Passa o peso de um pé para o outro com passos curtos para os lados.", "Movimento ritmado, sem saltos."),
    "3671-5MRH8H2.gif", timed = true)

private val stepTouch = home("3672", "Passo lateral com toque no chão", "back and forth step", "Sistema cardiovascular", "glúteos, quadríceps, oblíquos", CORPO, A,
    listOf("Dá um passo largo para o lado e flete esse joelho.", "Leva a mão contrária em direção ao pé.", "Volta ao centro e repete para o outro lado.", "Ritmo constante, sem saltos."),
    "3672-fNGumX0.gif", timed = true)

private val broadJump = home("1472", "Salto em comprimento", "forward jump", "Quadríceps", "glúteos, gémeos", CORPO, S,
    listOf("Pés à largura da anca, braços atrás.", "Salta para a frente o mais longe que puderes.", "Aterra suave a fletir os joelhos.", "Volta a andar ao ponto de partida."),
    "1472-uZKq7lo.gif", legs = true, timed = true)

private val burpee = home("1160", "Burpee", "burpee", "Sistema cardiovascular", "quadríceps, peitorais, ombros, core", CORPO, P,
    listOf("De pé, agacha e põe as mãos no chão.", "Salta com os pés para trás até à prancha.", "Salta com os pés de volta às mãos.", "Salta para cima com os braços acima da cabeça."),
    "1160-dK9394r.gif", timed = true)

private val mountainClimber = home("0630", "Escalador", "mountain climber", "Sistema cardiovascular", "abdominais, ombros, quadríceps", CORPO, P,
    listOf("Prancha alta, mãos debaixo dos ombros.", "Leva um joelho ao peito e volta.", "Troca de perna depressa, como a correr.", "Anca baixa e estável."),
    "0630-RJgzwny.gif", timed = true)

private val bearCrawl = home("3360", "Marcha do urso", "bear crawl", "Sistema cardiovascular", "ombros, quadríceps, abdominais", CORPO, S,
    listOf("De gatas, joelhos uns centímetros acima do chão.", "Avança com mão e pé opostos ao mesmo tempo.", "Costas direitas e anca baixa.", "Anda para a frente e para trás, no espaço que tiveres."),
    "3360-0Yz8WdV.gif", timed = true)

private val shadowBoxing = home("2271", "Boxe no ar", "left hook. boxing", "Deltoides", "oblíquos, sistema cardiovascular", CORPO, S,
    listOf("Pés afastados, um à frente do outro, joelhos fletidos.", "Mãos à frente da cara.", "Dá ganchos e diretos a rodar a anca e o ombro.", "Ritmo vivo, sem esticar de mais os cotovelos."),
    "2271-hoXt6wv.gif", timed = true)

private val inchworm = home("1471", "Lagarta", "inchworm", "Abdominais", "ombros, isquiotibiais", CORPO, A,
    listOf("De pé, dobra-te e põe as mãos no chão.", "Caminha com as mãos para a frente até à prancha.", "Volta com as mãos até aos pés e levanta-te."),
    "1471-ZgsNQ6d.gif", timed = true)

// ---------------------------------------------------------------- Mobilidade

private val worldsGreatest = home("1604", "O melhor alongamento do mundo", "world greatest stretch", "Anca", "isquiotibiais, coluna, ombros", CORPO, A,
    listOf("Dá um passo largo à frente e põe as mãos no chão, por dentro do pé.", "Leva o cotovelo do lado da perna da frente em direção ao chão.", "Roda o tronco e estica esse braço para o teto.", "Volta a pôr a mão no chão; troca de lado."),
    "1604-DFGXwZr.gif", repNote = "por lado", timed = true)

private val butterfly = home("1494", "Borboleta", "butterfly yoga pose", "Adutores", "anca", CORPO, A,
    listOf("Sentado, plantas dos pés juntas, joelhos abertos.", "Agarra os pés e cresce pela coluna.", "Deixa os joelhos descer devagar, sem forçar.", "Inclina-te um pouco à frente para alongar mais."),
    "1494-bWlZvXh.gif", timed = true)

private val hugKnees = home("1418", "Joelhos ao peito", "hug keens to chest", "Lombar", "glúteos", CORPO, A,
    listOf("Deitado de costas, abraça os dois joelhos.", "Puxa-os suavemente para o peito.", "Respira fundo e deixa a lombar relaxar."),
    "1418-znP9SIh.gif", timed = true)

private val lyingTwist = home("3639", "Torção deitado", "bent knee lying twist (male)", "Oblíquos", "lombar, glúteos", CORPO, A,
    listOf("Deitado de costas, joelhos fletidos e braços abertos.", "Deixa os dois joelhos cair para um lado, ombros no chão.", "Respira fundo e mantém.", "Troca de lado."),
    "3639-6sYyrRX.gif", repNote = "por lado", timed = true)

private val rockingFrog = home("2571", "Rã a balançar", "rocking frog stretch", "Adutores", "glúteos, anca", CORPO, A,
    listOf("De gatas, afasta os joelhos o mais que conseguires, pés para fora.", "Apoia-te nos antebraços.", "Balança a anca devagar para trás e para a frente."),
    "2571-2Dk4xQV.gif", timed = true)

private val runnersStretch = home("1585", "Alongamento do corredor", "runners stretch", "Isquiotibiais", "gémeos, lombar", CORPO, A,
    listOf("De pé, um pé meio passo à frente com o calcanhar no chão.", "Dobra-te pela anca com as costas direitas e leva as mãos ao pé da frente.", "Mantém e respira; troca de perna."),
    "1585-0mB6wHO.gif", repNote = "por lado", timed = true)

private val hamstringStretch = home("1511", "Alongamento dos isquiotibiais deitado", "hamstring stretch", "Isquiotibiais", "gémeos", CORPO, A,
    listOf("Deitado de costas, sobe uma perna esticada.", "Agarra atrás da coxa ou da barriga da perna.", "Puxa devagar até sentires o alongamento; a outra perna fica no chão.", "Mantém e troca."),
    "1511-99rWm7w.gif", repNote = "por lado", timed = true)

private val seatedWide = home("1587", "Pernas afastadas sentado", "seated wide angle pose sequence", "Adutores", "isquiotibiais, lombar", CORPO, A,
    listOf("Sentado, pernas bem afastadas e esticadas.", "Inclina-te à frente com as costas direitas.", "Leva o peito a cada perna e depois ao centro."),
    "1587-HIgYKAB.gif", timed = true)

private val sphinx = home("1362", "Esfinge", "sphinx", "Lombar", "abdominais", CORPO, A,
    listOf("Deitado de barriga para baixo, cotovelos debaixo dos ombros.", "Levanta o peito, ombros longe das orelhas.", "Anca e pernas relaxadas no chão; respira e mantém."),
    "1362-DIVyqrU.gif", timed = true)

private val cobra = home("1366", "Cobra", "upward facing dog", "Lombar", "abdominais, peitorais", CORPO, A,
    listOf("Deitado de barriga para baixo, mãos ao lado do peito.", "Estica os braços e levanta o peito, olhar em frente.", "Pernas e anca relaxadas perto do chão.", "Respira e mantém."),
    "1366-01qpYSe.gif", timed = true)

private val kneelingLat = home("1346", "Alongamento do dorsal de joelhos", "kneeling lat stretch", "Dorsais", "ombros, lombar", CORPO, A,
    listOf("De joelhos, mãos no chão à frente.", "Senta-te para trás em direção aos calcanhares, braços esticados.", "Leva as mãos para um lado para alongar mais esse dorsal.", "Respira fundo e mantém."),
    "1346-f38OEuO.gif", timed = true)

private val sideBend = home("0794", "Inclinação lateral em pé", "standing lateral stretch", "Dorsais", "oblíquos", CORPO, A,
    listOf("De pé, pés à largura da anca.", "Leva um braço por cima da cabeça.", "Inclina o tronco para o lado contrário, sem rodar.", "Mantém e troca."),
    "0794-1jXLYEw.gif", repNote = "por lado", timed = true)

private val spineStretch = home("1363", "Alongamento da coluna sentado", "spine stretch", "Lombar", "isquiotibiais", CORPO, A,
    listOf("Sentado, pernas esticadas à largura da anca, braços à frente.", "Enrola a coluna para a frente, vértebra a vértebra, e estica os braços.", "Volta a subir devagar."),
    "1363-JbC2iaV.gif", timed = true)

private val toeTouch = home("3212", "Toque nos pés", "basic toe touch (male)", "Isquiotibiais", "lombar", CORPO, A,
    listOf("De pé, pés à largura da anca, braços acima.", "Dobra-te à frente e leva as mãos aos pés, joelhos soltos.", "Sobe devagar, vértebra a vértebra, até esticar os braços."),
    "3212-BbfB8Gb.gif")

private val stepBackReach = home("1687", "Passo atrás com braços acima", "posterior step to overhead reach", "Flexores da anca", "ombros, quadríceps, abdominais", CORPO, A,
    listOf("Dá um passo atrás e desce ligeiramente.", "Ao mesmo tempo, estica os dois braços acima da cabeça.", "Sente o alongamento à frente da anca de trás.", "Volta e alterna as pernas."),
    "1687-ErqK3UL.gif", repNote = "6/lado")

private val seatedGlute = home("1424", "Alongamento do glúteo sentado", "seated glute stretch", "Glúteos", "anca, lombar", CORPO, A,
    listOf("Sentado no chão, cruza um pé por cima do joelho oposto.", "Abraça o joelho e puxa-o para o peito.", "Costas direitas; mantém e troca de lado."),
    "1424-DeDThfG.gif", repNote = "por lado", timed = true)

private val piriformis = home("2567", "Alongamento do piriforme na cadeira", "seated piriformis stretch", "Glúteos", "anca", CADEIRA, A,
    listOf("Sentado na beira de uma cadeira, pousa um tornozelo sobre o joelho oposto.", "Costas direitas, inclina o tronco à frente.", "Mantém e troca de lado."),
    "2567-QY39eBr.gif", repNote = "por lado", timed = true)

private val quadAllFours = home("1512", "Alongamento do quadríceps de gatas", "all fours squad stretch", "Quadríceps", "flexores da anca, ombros", CORPO, A,
    listOf("De gatas, joelhos debaixo da anca.", "Leva uma perna para trás e agarra o pé com a mão do mesmo lado.", "Puxa o calcanhar para o glúteo e mantém.", "Troca de lado."),
    "1512-qBcKorM.gif", repNote = "por lado", timed = true)

private val sideQuad = home("0613", "Alongamento do quadríceps deitado", "lying (side) quads stretch", "Quadríceps", "flexores da anca", CORPO, A,
    listOf("Deitado de lado, cabeça apoiada no braço.", "Agarra o pé de cima e leva o calcanhar ao glúteo.", "Joelhos juntos, anca à frente; mantém e troca."),
    "0613-BWnJR72.gif", repNote = "por lado", timed = true)

private val ironCross = home("1419", "Cruz de ferro", "iron cross stretch", "Glúteos", "lombar, oblíquos", CORPO, A,
    listOf("Deitado de barriga para cima, braços abertos.", "Leva uma perna esticada por cima do corpo em direção à mão oposta.", "Ombros no chão; volta e troca."),
    "1419-pZwUsKB.gif", repNote = "6/lado")

private val wallCalfStretch = home("1377", "Alongamento dos gémeos na parede", "calf stretch with hands against wall", "Gémeos", "sóleo", PAREDE, A,
    listOf("Mãos na parede, um pé atrás com a perna esticada.", "Calcanhar de trás no chão.", "Inclina-te para a parede até sentires a barriga da perna.", "Mantém e troca."),
    "1377-m0tCHqc.gif", repNote = "por lado", timed = true)

private val chestOpener = home("1167", "Abertura de peito", "dynamic chest stretch (male)", "Peitorais", "ombros", CORPO, A,
    listOf("De pé, braços esticados à frente à altura do peito.", "Abre os braços para trás, peito aberto.", "Volta à frente e repete com ritmo."),
    "1167-3uj0Ozg.gif", timed = true)

private val shoulderStretch = home("0669", "Alongamento do ombro", "rear deltoid stretch", "Deltoides", "costas (superior)", CORPO, A,
    listOf("Leva um braço esticado à frente do peito.", "Com a outra mão, puxa-o pelo cotovelo para junto do corpo.", "Ombro em baixo; mantém e troca."),
    "0669-xifhB5W.gif", repNote = "por lado", timed = true)

private val tricepsStretch = home("0643", "Alongamento do tríceps", "overhead triceps stretch", "Tríceps", "ombros, dorsais", CORPO, A,
    listOf("Leva um braço acima da cabeça e dobra o cotovelo.", "Com a outra mão, puxa o cotovelo para trás da cabeça.", "Mantém e troca."),
    "0643-Z5YStHW.gif", repNote = "por lado", timed = true)

private val upperBackStretch = home("1365", "Alongamento das costas", "upper back stretch", "Costas (superior)", "ombros", CORPO, A,
    listOf("De pé, entrelaça os dedos e estica os braços à frente.", "Arredonda as costas e afasta as omoplatas.", "Queixo ao peito; respira e mantém."),
    "1365-GSDioYu.gif", timed = true)

// ---------------------------------------------------------------- Plano em casa

private fun rx(sets: Int, reps: String, rpe: String, rest: String) = Prescription(sets, reps, rpe, rest)

/** At-home moves the gym plan borrows for its warm-up and cool-down. */
internal val SHARED_MOVES: List<PlanExercise> get() =
    listOf(worldsGreatest, inchworm, rockingFrog, runnersStretch, kneelingLat, cobra)

/**
 * Doses of the home plan. Reps for the strength work; seconds for holds (A), core in the cardio
 * day (S) and the intervals (P), which go 30/30, then 40/20, then 45/15.
 */
private val HOME_DOSING = Dosing(
    reps = mapOf(
        "B" to mapOf(P to rx(3, "8–12", "7", "75 s"), S to rx(3, "10–15", "7", "60 s"), A to rx(3, "12–15", "7", "45 s")),
        "H" to mapOf(P to rx(4, "8–12", "8", "75 s"), S to rx(3, "12–15", "8", "60 s"), A to rx(3, "12–15", "8", "45 s")),
        "D" to mapOf(P to rx(2, "8–10", "6", "75 s"), S to rx(2, "10–12", "6", "60 s"), A to rx(2, "10–12", "6", "45 s")),
        "F" to mapOf(P to rx(4, "6–10", "8–9", "90 s"), S to rx(3, "8–12", "8–9", "75 s"), A to rx(3, "10–15", "8–9", "45 s")),
        "T" to mapOf(P to rx(3, "6–10", "9", "2 min"), S to rx(2, "8–12", "8", "75 s"), A to rx(2, "10–15", "8", "45 s")),
    ),
    timed = mapOf(
        "B" to mapOf(P to rx(5, "30 s", "7–8", "30 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(3, "30 s", "7", "30 s")),
        "H" to mapOf(P to rx(5, "40 s", "8", "20 s"), S to rx(3, "40 s", "8", "20 s"), A to rx(3, "40 s", "8", "30 s")),
        "D" to mapOf(P to rx(3, "30 s", "6", "30 s"), S to rx(2, "30 s", "6", "30 s"), A to rx(2, "30 s", "6", "30 s")),
        "F" to mapOf(P to rx(5, "45 s", "8–9", "15 s"), S to rx(3, "45 s", "8–9", "15 s"), A to rx(3, "45 s", "8–9", "30 s")),
        "T" to mapOf(P to rx(5, "45 s", "9", "15 s"), S to rx(3, "45 s", "8", "15 s"), A to rx(2, "45 s", "8", "30 s")),
    ),
)

// Warm-up, cool-down: the same in every phase.
private val jogWarmUp = runInPlace.always("4 min", "3–4")
private val stepWarmUp = stepTouch.always("4 min", "3–4")
private val openHips = worldsGreatest.always("30 s por lado", "3")
private val walkOut = inchworm.always("45 s", "3")
private val quadCoolDown = quadAllFours.always("30 s por lado", "2–3")
private val latCoolDown = kneelingLat.always("45 s", "2–3")
private val gluteCoolDown = seatedGlute.always("30 s por lado", "2–3")
private val cobraCoolDown = cobra.always("45 s", "2–3")
private val hamstringCoolDown = runnersStretch.always("30 s por lado", "2–3")

/**
 * Twelve weeks at home: three full-body days (Monday, Wednesday, Friday) and a Saturday of
 * intervals and core. Every day has a squat or lunge, a push-up, a towel row, a bridge, a second
 * push, back or core work; each phase swaps in harder versions.
 */
internal val HOME_PLAN = TrainingProgram(
    id = HOME_PLAN_ID,
    name = "Corpo inteiro em casa",
    goal = "Músculo e condição física",
    level = "Iniciante a intermédio",
    daysPerWeek = 4,
    weeks = 12,
    sessionMinutes = 55,
    summary = "Três dias de força com o peso do corpo e um sábado de intervalos e core.",
    rhythmLabel = "3 dias + cardio",
    days = listOf(
        day(
            "EA", "Corpo A", "Segunda",
            listOf(jogWarmUp, openHips, splitSquat, pushUp, towelRow.role(P), gluteBridge, chairDips, backExtension.role(A), deadBug, quadCoolDown),
            listOf(jogWarmUp, openHips, bulgarianSquat, declinePushUp, towelRowOneArm.role(P), chairBridge.role(S), chairDipsStraight, swimmer.role(A), birdDogPlank.clock(), quadCoolDown),
            listOf(jogWarmUp, openHips, pistolSquat, archerPushUp, towelSquatRow.role(P), singleLegBridge, diamondPushUp, swimmer.role(A), shoulderTap, quadCoolDown),
        ),
        day(
            "EB", "Corpo B", "Quarta",
            listOf(stepWarmUp, walkOut, forwardLunge, widePushUp, towelSquatRow.role(P), hinduPushUp, bridgeMarch, standingArcher.note("8/lado"), sidePlank, latCoolDown),
            listOf(stepWarmUp, walkOut, walkingLunge.role(P), shoulderTapPushUp, towelRow.role(P), pikeCobra, twistBridge.role(S), backExtension.role(A), sidePlankAbduction.clock("por lado"), latCoolDown),
            listOf(stepWarmUp, walkOut, jumpLunge.role(P), clockPushUp, towelRow.role(P), pikeCobra, chairBridge.role(S), standingArcher.note("8/lado"), copenhagen, latCoolDown),
        ),
        day(
            "EC", "Corpo C", "Sexta",
            listOf(jogWarmUp, openHips, overheadSquat.note("15–20"), closePushUp.role(P), towelRow.role(P), chairBridge.role(S), pikeCobra, calfRaise, reverseCrunch, gluteCoolDown),
            listOf(jogWarmUp, openHips, jumpSquat.copy(timed = false), diamondPushUp.role(P), towelSquatRow.role(P), gluteBridge, hinduPushUp, stepCalf, vUp.role(A), gluteCoolDown),
            listOf(jogWarmUp, openHips, deepSquatJump, plyoPushUp.role(P), towelRowOneArm.role(P), chairBridge.role(S), hinduPushUp, donkeyCalf, vUp.role(A), gluteCoolDown),
        ),
        day(
            "ED", "Cardio e core", "Sábado",
            listOf(
                stepWarmUp, walkOut, jumpingJacks, highKnees.role(P), mountainClimber, skater.role(P), squatJack, shadowBoxing.role(P),
                crossClimber.role(S), bicycle.clock().role(S), russianTwist.clock(), cobraCoolDown, hamstringCoolDown,
            ),
            listOf(
                stepWarmUp, walkOut, starJump, highKnees.role(P), mountainClimber, skater.role(P), burpee, quickFeet.role(P),
                crossClimber.role(S), tuckCrunch.clock().role(S), russianTwist.clock(), cobraCoolDown, hamstringCoolDown,
            ),
            listOf(
                stepWarmUp, walkOut, starJump, jumpSquat, mountainClimber, skater.role(P), burpee, shadowBoxing.role(P),
                crossClimber.role(S), cocoon.clock().role(S), russianTwist.clock(), cobraCoolDown, hamstringCoolDown,
            ),
        ),
    ),
    pattern = listOf(0, -1, 1, -1, 2, 3, -1),
    phases = listOf(
        PhaseBand(
            3, "B", "Fase 1 · Base", stage = 0,
            about = "3 séries de 8–12, esforço 7. Aprende os movimentos e para 2–3 repetições antes da falha. Intervalos 30 s / 30 s.",
        ),
        PhaseBand(
            7, "H", "Fase 2 · Volume", stage = 1,
            about = "Versões mais difíceis e 4 séries nos exercícios principais, esforço 8. Intervalos 40 s / 20 s.",
        ),
        PhaseBand(
            8, "D", "Deload", stage = 1,
            about = "Metade das séries, esforço 6. O corpo recupera para a fase seguinte.",
        ),
        PhaseBand(
            11, "F", "Fase 3 · Intensidade", stage = 2,
            about = "As variações mais difíceis: pistol, flexão arqueiro, saltos. 6–10 repetições, esforço 8–9. Intervalos 45 s / 15 s.",
        ),
        PhaseBand(
            12, "T", "Semana 12 · Testar", stage = 2,
            about = "Menos séries e 2 min de descanso. Na última série de cada exercício principal, o máximo de repetições com boa técnica.",
        ),
    ),
    home = true,
    dosing = HOME_DOSING,
)

// ---------------------------------------------------------------- Planos antigos (doses)

/** Corpo inteiro em casa: short sessions, short rests. */
private val BASE_DOSING = Dosing(
    reps = mapOf(
        "C1" to mapOf(P to rx(3, "8–12", "6–7", "60 s"), S to rx(3, "10–12", "7", "60 s"), A to rx(2, "12–15", "7", "45 s")),
        "C2" to mapOf(P to rx(3, "10–12", "7–8", "60 s"), S to rx(3, "10–15", "8", "60 s"), A to rx(3, "12–15", "8", "45 s")),
        "CDL" to mapOf(P to rx(2, "8–10", "6", "60 s"), S to rx(2, "10", "6", "60 s"), A to rx(2, "10–12", "6", "45 s")),
    ),
    timed = mapOf(
        "C1" to mapOf(P to rx(3, "30 s", "6–7", "45 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(2, "30 s", "7", "30 s")),
        "C2" to mapOf(P to rx(3, "40 s", "7–8", "45 s"), S to rx(3, "40 s", "8", "30 s"), A to rx(3, "30 s", "8", "30 s")),
        "CDL" to mapOf(P to rx(2, "30 s", "6", "45 s"), S to rx(2, "30 s", "6", "30 s"), A to rx(2, "20 s", "6", "30 s")),
    ),
)

/** Força em casa: more sets; the harder variations do the rest. */
private val STRENGTH_DOSING = Dosing(
    reps = mapOf(
        "S1" to mapOf(P to rx(4, "8–12", "7", "75 s"), S to rx(3, "10–15", "7", "60 s"), A to rx(3, "12–15", "7", "45 s")),
        "S2" to mapOf(P to rx(4, "8–12", "8", "90 s"), S to rx(4, "10–12", "8", "60 s"), A to rx(3, "12–15", "8", "45 s")),
        "S3" to mapOf(P to rx(4, "6–10", "8", "90 s"), S to rx(4, "8–12", "8–9", "75 s"), A to rx(3, "10–15", "8–9", "45 s")),
        "SDL" to mapOf(P to rx(3, "8", "6", "75 s"), S to rx(2, "10", "6", "60 s"), A to rx(2, "12", "6", "45 s")),
    ),
    timed = mapOf(
        "S1" to mapOf(P to rx(3, "40 s", "7", "45 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(3, "30 s", "7", "30 s")),
        "S2" to mapOf(P to rx(3, "45 s", "8", "45 s"), S to rx(3, "40 s", "8", "30 s"), A to rx(3, "40 s", "8", "30 s")),
        "S3" to mapOf(P to rx(4, "45 s", "8–9", "45 s"), S to rx(3, "45 s", "8–9", "30 s"), A to rx(3, "45 s", "8–9", "30 s")),
        "SDL" to mapOf(P to rx(2, "30 s", "6", "45 s"), S to rx(2, "30 s", "6", "30 s"), A to rx(2, "30 s", "6", "30 s")),
    ),
)

/** HIIT: work and rest in seconds; every round of a block is one set. */
private val INTERVAL_DOSING = run {
    val timed = mapOf(
        "I1" to mapOf(P to rx(4, "30 s", "7–8", "30 s"), S to rx(3, "30 s", "7–8", "30 s"), A to rx(3, "30 s", "7", "30 s")),
        "I2" to mapOf(P to rx(4, "40 s", "8", "20 s"), S to rx(4, "40 s", "8", "20 s"), A to rx(3, "40 s", "8", "20 s")),
        "I3" to mapOf(P to rx(5, "45 s", "8–9", "15 s"), S to rx(4, "45 s", "8–9", "15 s"), A to rx(2, "45 s", "8", "15 s")),
    )
    Dosing(
        reps = mapOf(
            "I1" to mapOf(P to rx(4, "10–12", "7–8", "30 s"), S to rx(3, "10–12", "7–8", "30 s"), A to rx(3, "10–12", "7", "30 s")),
            "I2" to mapOf(P to rx(4, "12–15", "8", "20 s"), S to rx(4, "12–15", "8", "20 s"), A to rx(3, "12–15", "8", "20 s")),
            "I3" to mapOf(P to rx(5, "12–15", "8–9", "15 s"), S to rx(4, "12–15", "8–9", "15 s"), A to rx(2, "12–15", "8", "15 s")),
        ),
        timed = timed,
    )
}

/** Core e mobilidade: steady core work, then gentle holds. */
private val MOBILITY_DOSING = Dosing(
    reps = mapOf(
        "M1" to mapOf(P to rx(3, "8–10", "6–7", "45 s"), S to rx(3, "10–12", "7", "30 s"), A to rx(2, "8–10", "5", "30 s")),
        "M2" to mapOf(P to rx(3, "10–12", "7–8", "45 s"), S to rx(3, "12–15", "8", "30 s"), A to rx(2, "10–12", "5", "30 s")),
    ),
    timed = mapOf(
        "M1" to mapOf(P to rx(3, "30 s", "7", "30 s"), S to rx(3, "30 s", "7", "30 s"), A to rx(2, "30 s", "4–5", "15 s")),
        "M2" to mapOf(P to rx(3, "40 s", "8", "30 s"), S to rx(3, "40 s", "8", "30 s"), A to rx(2, "40 s", "4–5", "15 s")),
    ),
)

// ---------------------------------------------------------------- Planos antigos

/** The four at-home plans of the first library, as they were. */
internal val LEGACY_HOME_PROGRAMS: List<TrainingProgram> = listOf(
    TrainingProgram(
        id = "casa-corpo",
        name = "Corpo inteiro em casa",
        goal = "Condição física",
        level = "Iniciante",
        daysPerWeek = 3,
        weeks = 8,
        sessionMinutes = 30,
        summary = "Três treinos curtos de corpo inteiro. Da semana 4, versões mais difíceis.",
        days = listOf(
            day(
                "CA", "Corpo A", "Segunda",
                listOf(airSquat, inclinePushUp, towelRow, gluteBridge, deadBug, kneeTapPlank),
                listOf(splitSquat, pushUp, towelRowOneArm, bridgeMarch, reverseCrunch, shoulderTap),
            ),
            day(
                "CB", "Corpo B", "Quarta",
                listOf(forwardLunge, kneePushUp, backExtension, chairDips, calfRaise, crunch),
                listOf(lungeTwist, widePushUp, swimmer, chairDipsStraight, singleCalf, crossCrunch),
            ),
            day(
                "CC", "Corpo C", "Sexta",
                listOf(overheadSquat, closeKneePushUp, pelvicBridge, standingArcher, sideLegRaise, plankTwist),
                listOf(curtsySquat.role(P), closePushUp, singleLegBridge, towelSquatRow.role(A), sidePlankAbduction, buttUps),
            ),
        ),
        pattern = listOf(0, -1, 1, -1, 2, -1, -1),
        phases = listOf(
            PhaseBand(3, "C1", "Fase 1 · Aprender os movimentos", stage = 0),
            PhaseBand(6, "C2", "Fase 2 · Versões mais difíceis", stage = 1),
            PhaseBand(7, "CDL", "Deload", stage = 1),
            PhaseBand(8, "C2", "Semana 8 · Consolidar", stage = 1),
        ),
        home = true,
        dosing = BASE_DOSING,
    ),
    TrainingProgram(
        id = "casa-forca",
        name = "Força em casa",
        goal = "Força",
        level = "Intermédio",
        daysPerWeek = 4,
        weeks = 12,
        sessionMinutes = 45,
        summary = "Superior e inferior, duas vezes cada. Cada fase traz progressões mais difíceis.",
        days = listOf(
            day(
                "FSA", "Superior A", "Segunda",
                listOf(pushUp, towelRow.role(P), hinduPushUp, floorDips, scapPushUp, birdDogPlank),
                listOf(declinePushUp, towelRowOneArm.role(P), pikeCobra, chairDipsStraight, pushUpPlus, plankUpDown),
                listOf(archerPushUp, towelSquatRow.role(P), pushUpSidePlank, sidePushUp, isoWipers, buttUps),
            ),
            day(
                "FIA", "Inferior A", "Terça",
                listOf(splitSquat, gluteBridge.role(P), forwardLunge.role(S), stepCalf, wallSitMarch, deadBug),
                listOf(bulgarianSquat, chairBridge, walkingLunge, singleCalf, wallSitLeg, reverseCrunch),
                listOf(pistolSquat, singleLegBridge.role(P), jumpLunge, donkeyCalf, copenhagen, vUp.role(A)),
            ),
            day(
                "FSB", "Superior B", "Quinta",
                listOf(widePushUp, towelRowOneArm.role(P), kneelingTriceps, backExtension, bicycle, inclineSidePlank),
                listOf(shoulderTapPushUp, towelRow.role(P), closePushUp, swimmer, heelTouch, sidePlank),
                listOf(clockPushUp, towelSquatRow.role(P), diamondPushUp, swimmer, tuckCrunch, sidePlankAbduction),
            ),
            day(
                "FIB", "Inferior B", "Sexta",
                listOf(overheadSquat, pelvicBridge.role(P), curtsySquat, sideLegRaise, sideAdduction, calfRaise),
                listOf(overheadSquatTwist, bridgeMarch.role(P), lungeTwist.role(S), standingAbduction, sideAdduction, stepCalf),
                listOf(deepSquatJump, twistBridge, kneeDriveLunge, standingAbduction, sideAdduction, donkeyCalf),
            ),
        ),
        pattern = listOf(0, 1, -1, 2, 3, -1, -1),
        phases = listOf(
            PhaseBand(4, "S1", "Fase 1 · Base", stage = 0),
            PhaseBand(7, "S2", "Fase 2 · Progressão", stage = 1),
            PhaseBand(8, "SDL", "Deload", stage = 1),
            PhaseBand(11, "S3", "Fase 3 · Variações difíceis", stage = 2),
            PhaseBand(12, "S2", "Semana 12 · Consolidar", stage = 2),
        ),
        home = true,
        dosing = STRENGTH_DOSING,
    ),
    TrainingProgram(
        id = "casa-hiit",
        name = "HIIT em casa",
        goal = "Cardio",
        level = "Intermédio",
        daysPerWeek = 3,
        weeks = 6,
        sessionMinutes = 24,
        summary = "Intervalos de 30/30, depois 40/20 e 45/15. Saltos, burpees e core.",
        days = listOf(
            day(
                "HA", "Pernas e saltos", "Segunda",
                listOf(jumpingJacks, halfSquatJump, skater, highKnees, scissorJumps, quickFeet),
                listOf(starJump, jumpSquat, skater, jumpLunge.clock().role(S), kneeDriveLunge.clock().role(A), runInPlace),
                listOf(squatJack, jumpSquat, broadJump, jumpLunge.clock().role(S), highKnees.role(A), quickFeet),
            ),
            day(
                "HB", "Corpo inteiro", "Quarta",
                listOf(burpee, mountainClimber, bearCrawl, shadowBoxing, inchworm, wallHighKnees),
                listOf(burpee, crossClimber.role(P), bearCrawl, shadowBoxing, inchworm, runInPlace),
                listOf(burpee, mountainClimber, plyoPushUp.clock(), spiderPushUp.clock(), inchworm, highKnees.role(A)),
            ),
            day(
                "HC", "Core e cardio", "Sexta",
                listOf(shoulderTap.role(P), bicycle.clock().role(P), russianTwist.clock(), heelTouch.clock().role(S), skiStep, stepTouch),
                listOf(crossClimber.role(P), cocoon.clock(), russianTwist.clock(), tuckCrunch.clock().role(S), plankUpDown.clock(), jumpingJacks.role(A)),
                listOf(mountainClimber, vUp.clock(), russianTwist.clock(), bicycle.clock().role(S), birdDogPlank.clock(), starJump.role(A)),
            ),
        ),
        pattern = listOf(0, -1, 1, -1, 2, -1, -1),
        phases = listOf(
            PhaseBand(2, "I1", "Fase 1 · 30 s / 30 s", stage = 0),
            PhaseBand(4, "I2", "Fase 2 · 40 s / 20 s", stage = 1),
            PhaseBand(6, "I3", "Fase 3 · 45 s / 15 s", stage = 2),
        ),
        home = true,
        dosing = INTERVAL_DOSING,
    ),
    TrainingProgram(
        id = "casa-core",
        name = "Core e mobilidade",
        goal = "Core e mobilidade",
        level = "Iniciante",
        daysPerWeek = 3,
        weeks = 6,
        sessionMinutes = 28,
        summary = "Abdominais, pranchas e alongamentos, em sessões calmas de meia hora.",
        days = listOf(
            day(
                "MA", "Core e anca", "Terça",
                listOf(deadBug.role(P), curlUp, hipRaise, kneeTapPlank.role(P), worldsGreatest, butterfly, hugKnees, hamstringStretch),
                listOf(cocoon, sitUp, kneeTuck, buttUps.role(P), rockingFrog, runnersStretch, lyingTwist, seatedWide),
            ),
            day(
                "MB", "Rotação e coluna", "Quinta",
                listOf(sidePlank.role(P), elbowKnee, crabToeTouch, birdDogPlank.role(P), sphinx, kneelingLat, spineTwist, toeTouch),
                listOf(plankTwist.role(P), russianTwist, obliqueCrunch, crossCrunch.role(S), cobra, sideBend, spineStretch, stepBackReach),
            ),
            day(
                "MC", "Ancas e ombros", "Sábado",
                listOf(reversePlank, kneeTouchCrunch, frogCrunch, seatedGlute, quadAllFours, shoulderStretch, tricepsStretch, wallCalfStretch),
                listOf(vUp, tuckCrunch.role(S), heelTouch.role(S), piriformis, sideQuad, upperBackStretch, chestOpener, ironCross),
            ),
        ),
        pattern = listOf(-1, 0, -1, 1, -1, 2, -1),
        phases = listOf(
            PhaseBand(3, "M1", "Fase 1 · Base", stage = 0),
            PhaseBand(6, "M2", "Fase 2 · Mais tempo", stage = 1),
        ),
        home = true,
        dosing = MOBILITY_DOSING,
    ),
)
