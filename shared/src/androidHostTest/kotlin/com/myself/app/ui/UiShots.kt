package com.myself.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.myself.app.nutri.NutriScreen
import com.myself.app.nutri.NutriUi
import com.myself.app.nutri.decodeNutriPlan
import com.myself.app.saude.SaudeDetail
import com.myself.app.saude.SaudeScreen
import com.myself.app.saude.SaudeTopic
import com.myself.app.saude.sampleSaude
import com.myself.app.treino.LoggedExercise
import com.myself.app.treino.LoggedSet
import com.myself.app.treino.ExercisePreview
import com.myself.app.treino.PlanDetail
import com.myself.app.treino.PlanLibrary
import com.myself.app.treino.ProgressScreen
import com.myself.app.treino.TreinoScreen
import com.myself.app.treino.TreinoSession
import com.myself.app.treino.TreinoUi
import com.myself.app.treino.blankSession
import com.myself.app.treino.nextWorkout
import com.myself.app.treino.prescriptionFor
import com.myself.app.treino.programById
import com.myself.app.treino.weekStrip
import com.myself.app.ui.theme.HealthSyncTheme
import com.myself.app.ui.theme.NavBar
import com.myself.app.ui.theme.TextPrimary
import java.io.File
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_nav_chart
import com.myself.app.resources.ic_nav_home

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class UiShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun mais() = shot("mais") {
        MaisScreen(onSaude = {}, onRede = {}, onMente = {}, onDefinicoes = {})
    }

    @Test
    fun hoje() = shot("hoje") {
        val program = programById(com.myself.app.treino.GYM_PLAN_ID)
        val day = program.days.first()
        val start = LocalDate.parse("2026-11-09")
        val today = LocalDate.parse("2026-11-09")
        val next = nextWorkout(program, start, today)
        val nextDay = program.days.first { it.id == next.dayId }
        HomeScreen(
            treino = HojeTreino(
                plan = program,
                sessionTitle = day.label,
                heroGif = com.myself.app.treino.heroGif(day.exercises),
                exerciseCount = day.exercises.size,
                sessionDuration = com.myself.app.treino.durationLabel(com.myself.app.treino.sessionSeconds(program, 1, day.exercises, light = false)),
                nextWhen = "${nextDay.weekdayName} · ${nextDay.label}",
            ),
            week = weekStrip(program, start, today, emptyList()),
            greeting = "Bom dia",
            dateLabel = "segunda, 9 de novembro",
            hoje = HojeSaude(sleep = "7h12", steps = "8 420", protein = "142 g"),
            proxima = ProximaRefeicao(
                "Overnight oats de skyr e frutos vermelhos",
                "527 kcal · 29 g",
                "img/overnight-oats-skyr.jpg",
                fasting = "16:8 · Em jejum",
            ),
            rede = RedeHoje(
                listOf(
                    com.myself.app.rede.FollowUp("1", "Marta Silva", 74),
                    com.myself.app.rede.FollowUp("2", "Pedro Alves", 41),
                ),
            ),
            onPlans = {},
            onStart = {},
            onSettings = {},
            onHealth = {},
            dia = listOf(
                DiaLinha("Treino", false),
                DiaLinha("Almoço", true),
                DiaLinha("Mente", false),
            ),
        )
    }

    /** A fresh install: no plan, so the workout card suggests making one; nothing trained, so no week. */
    @Test
    fun hojeSemPlano() = shot("hoje-sem-plano") {
        HomeScreen(
            treino = null,
            week = emptyList(),
            greeting = "Boa tarde, Ana",
            dateLabel = "quinta, 12 de novembro",
            proxima = ProximaRefeicao("Frango com arroz e brócolos", "612 kcal · 48 g", "img/overnight-oats-skyr.jpg"),
            onPlans = {},
            onStart = {},
            onSettings = {},
            dia = listOf(DiaLinha("Almoço", true), DiaLinha("Lanche", false), DiaLinha("Jantar", false)),
        )
    }

    @Test
    fun saude() = shot("saude") {
        val days = sampleSaude()
        SaudeScreen(days, days.last().date, loading = false, onSelect = {}, onOpen = {})
    }

    @Test
    fun saudeSono() = detail(SaudeTopic.SONO, "saude-sono")

    @Test
    fun saudeAtividade() = detail(SaudeTopic.ATIVIDADE, "saude-atividade")

    @Test
    fun saudeCoracao() = detail(SaudeTopic.CORACAO, "saude-coracao")

    @Test
    fun saudeCorpo() = detail(SaudeTopic.CORPO, "saude-corpo")

    @Test
    fun saudeAlimentacao() = detail(SaudeTopic.ALIMENTACAO, "saude-alimentacao")

    @Test
    fun saudeComidaVazia() = shot("saude-comida-vazia") {
        val days = sampleSaude()
        val empty = days.first { !it.food.logged }
        SaudeDetail(SaudeTopic.ALIMENTACAO, days, empty.date, range = 7, onRange = {}, onBack = {})
    }

    private fun detail(topic: SaudeTopic, name: String) = shot(name) {
        val days = sampleSaude()
        SaudeDetail(topic, days, days.last().date, range = 7, onRange = {}, onBack = {})
    }

    @Test
    fun planos() = shot("planos") {
        PlanLibrary(activeId = com.myself.app.treino.GYM_PLAN_ID, onOpen = {}, onBack = {})
    }

    @Test
    fun planoDetalhe() = shot("plano-detalhe") {
        PlanDetail(program = programById(com.myself.app.treino.GYM_PLAN_ID), active = false, onBack = {}, onStart = {})
    }

    /** Scrolled to the last exercise: the day chips stay pinned under the top edge. */
    @Test
    fun planoDetalheFixo() {
        rule.setContent {
            HealthSyncTheme {
                PlanDetail(program = programById(com.myself.app.treino.GYM_PLAN_ID), active = false, onBack = {}, onStart = {})
            }
        }
        rule.onNodeWithTag("plan-detail-list").performScrollToIndex(9)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "plano-detalhe-fixo.png"))
    }

    @Test
    fun treinoExercicio() = shot("treino-exercicio") {
        val program = programById(com.myself.app.treino.GYM_PLAN_ID)
        val day = program.days.first()
        ExercisePreview(
            title = "${day.label} · Semana 1",
            exercises = day.exercises,
            doses = day.exercises.map { prescriptionFor(program, 1, it, light = false) },
            index = 3,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun treinoEsforco() = shot("treino-esforco") {
        val program = programById(com.myself.app.treino.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        TreinoScreen(
            state = TreinoUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Fase 1 · Base e técnica",
                light = false,
                page = "lista",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun treinoPlayer() = shot("treino-player") { playerShot(done = false) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun treinoPlayerConcluido() = shot("treino-player-concluido") { playerShot(done = true) }

    @androidx.compose.runtime.Composable
    private fun playerShot(done: Boolean) {
        val program = programById(com.myself.app.treino.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        TreinoScreen(
            state = TreinoUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Fase 1 · Base e técnica",
                exerciseIndex = 2,
                session = blankSession(start, 1, "GA", false, program).let { session ->
                    session.copy(
                        exercises = session.exercises.mapIndexed { index, exercise ->
                            if (index < 2) {
                                exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                            } else if (index == 2) {
                                exercise.copy(
                                    sets = exercise.sets.map { set ->
                                        set.copy(done = done, kg = 40.0, reps = 8)
                                    },
                                )
                            } else {
                                exercise
                            }
                        },
                    )
                },
                page = "sessao",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    @Test
    fun treino() = shot("treino") {
        val program = programById(com.myself.app.treino.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        TreinoScreen(
            state = TreinoUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Fase 1 · Base e técnica",
                exerciseIndex = 2,
                session = blankSession(start, 1, "GA", false, program).let { session ->
                    session.copy(
                        exercises = session.exercises.mapIndexed { index, exercise ->
                            if (index < 2) {
                                exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                            } else if (index == 2) {
                                exercise.copy(
                                    sets = exercise.sets.mapIndexed { setIndex, set ->
                                        set.copy(done = setIndex == 0, kg = 40.0, reps = 8)
                                    },
                                )
                            } else {
                                exercise
                            }
                        },
                    )
                },
                page = "sessao",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    /** Treino with no plan: the same card as on Hoje under the tab's title. */
    @Test
    fun treinoSemPlano() = shot("treino-sem-plano") {
        TreinoScreen(
            state = TreinoUi(page = "lista"),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    @Test
    fun progressoSemPlano() = shot("progresso-sem-plano") {
        ProgressScreen(history = emptyList(), program = null, start = LocalDate.parse("2026-11-09"))
    }

    @Test
    fun progressoVazio() = shot("progresso-vazio") {
        ProgressScreen(history = emptyList(), program = programById(com.myself.app.treino.GYM_PLAN_ID), start = LocalDate.parse("2026-11-09"))
    }

    @Test
    fun progresso() = shot("progresso") {
        val sets = listOf(LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true))
        // The first two were saved with the first 12-week plan; they carry over to the gym plan.
        val history = listOf(
            TreinoSession(
                date = "2026-11-09",
                week = 1,
                day = "A",
                finishedAt = "2026-11-09T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0043", "Agachamento com barra", "squat", sets = sets)),
            ),
            TreinoSession(
                date = "2026-11-11",
                week = 1,
                day = "B",
                finishedAt = "2026-11-11T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0085", "Peso morto romeno", "rdl", sets = sets)),
            ),
            TreinoSession(
                date = "2026-11-16",
                week = 2,
                day = "GA",
                planId = com.myself.app.treino.GYM_PLAN_ID,
                finishedAt = "2026-11-16T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0043", "Agachamento com barra", "squat", sets = listOf(LoggedSet(70.0, 6, true), LoggedSet(70.0, 6, true)))),
            ),
        )
        ProgressScreen(history = history, program = programById(com.myself.app.treino.GYM_PLAN_ID), start = LocalDate.parse("2026-11-09"))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = android.app.Application::class)
    fun definicoesNotificacoes() = shot("definicoes-notificacoes") {
        Column(Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 48.dp)) {
            NotificationSettings()
        }
    }

    @Test
    fun definicoes() = shot("definicoes") {
        DefinicoesScreen(
            state = UiState(
                healthAvailable = true,
                healthStatus = "Health Connect ligado.",
                grantedCount = 18,
                requiredCount = 18,
                historyGranted = true,
                historyFeatureAvailable = true,
                dataGranted = true,
                settingsComplete = true,
                baseUrl = "https://nas.example:5001",
                username = "alex",
                hasPassword = true,
                deviceTrusted = true,
                batteryUnrestricted = true,
            ),
            onSave = { _, _, _, _, _, _ -> null },
            onGrant = {},
            onHealthSettings = {},
            onInstall = {},
            onSync = {},
            onBackfill = {},
            onAllHistory = {},
            onAllowPast = {},
            onTest = {},
            onBattery = {},
            onOtp = {},
            onClearLog = {},
        )
    }

    @Test
    fun nutricaoLivre() = shot("nutricao-livre") {
        NutriScreen(nutri("plano"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun nutricao168() = shot("nutricao-168") {
        NutriScreen(nutri("plano", mode = "16:8", now = LocalTime(9, 0)), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun nutricao1410() = shot("nutricao-1410") {
        NutriScreen(nutri("plano", mode = "14:10", now = LocalTime(11, 0)), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun jejumJanela() = shot("jejum-janela-edit") {
        NutriScreen(
            nutri("plano", mode = "16:8", now = LocalTime(9, 0), editing = true),
            {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test
    fun dicasJejum() = shot("dicas-jejum") {
        NutriScreen(nutri("dicas"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun receita() = shot("receita") {
        NutriScreen(nutri("plano", recipe = "overnight-oats-skyr", servings = 1.0), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun receitas() = shot("receitas") {
        NutriScreen(nutri("receitas"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun compras() = shot("compras") {
        NutriScreen(nutri("compras"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    @Test
    fun dicas() = shot("dicas") {
        NutriScreen(nutri("dicas"), {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {})
    }

    private fun nutri(
        section: String,
        recipe: String? = null,
        servings: Double = 1.0,
        mode: String = "livre",
        now: LocalTime = LocalTime(8, 0),
        editing: Boolean = false,
    ): NutriUi {
        val file = listOf(
            java.io.File("src/commonMain/composeResources/files/nutri/plano_nutricao.json"),
            java.io.File("shared/src/commonMain/composeResources/files/nutri/plano_nutricao.json"),
        ).first { it.isFile }
        return NutriUi(
            plan = decodeNutriPlan(file.readText()),
            section = section,
            day = "Seg",
            selectedDate = LocalDate.parse("2026-11-09"),
            recipeId = recipe,
            servings = servings,
            gymDays = setOf("Seg", "Qua", "Sex"),
            loading = false,
            mode = mode,
            now = now,
            editingWindow = editing,
        )
    }

    @Test
    fun navInset() = shot("nav-inset") {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                Text(
                    "Hoje",
                    modifier = Modifier.padding(24.dp),
                    color = TextPrimary,
                    style = MaterialTheme.typography.headlineMedium,
                )
                Spacer(Modifier.weight(1f))
                NavBar(
                    items = listOf(
                        "Hoje" to Res.drawable.ic_nav_home,
                        "Treino" to Res.drawable.ic_fitness,
                        "Saúde" to Res.drawable.ic_health,
                        "Progresso" to Res.drawable.ic_nav_chart,
                    ),
                    selected = 2,
                    onSelect = {},
                    bottomInset = 48.dp,
                )
            }
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(48.dp).background(Color(0xE6000000)),
                contentAlignment = Alignment.Center,
            ) {
                Text("navegação do sistema", color = Color.White)
            }
        }
    }

    @Test
    fun menteLista() = shot("mente-lista") {
        com.myself.app.mente.MenteHub(emptyList(), {}, {}, {}, {}, initialFilter = "essenciais")
    }

    @Test
    fun menteMot() = shot("mente-mot") { com.myself.app.mente.MotPreview() }

    @Test
    fun menteRaciocinio() = shot("mente-raciocinio") { com.myself.app.mente.RaciocinioPreview() }

    @Test
    fun menteRostos() = shot("mente-rostos") { com.myself.app.mente.RostosPreview() }

    @Test
    fun menteBemestar() = shot("mente-bemestar") {
        com.myself.app.mente.MenteHub(emptyList(), {}, {}, {}, {}, initialFilter = "bemestar")
    }

    @Test
    fun menteInicio() = shot("mente-inicio") {
        com.myself.app.mente.MenteHub(
            attempts = com.myself.app.mente.sampleAttempts(),
            onClose = {},
            onSession = {},
            onPlay = {},
            onInfo = {},
        )
    }

    @Test
    fun menteSchulte() = shot("mente-schulte") { com.myself.app.mente.SchultePreview() }

    @Test
    fun menteStroop() = shot("mente-stroop") { com.myself.app.mente.StroopPreview() }

    @Test
    fun menteNback() = shot("mente-nback") { com.myself.app.mente.NBackPreview() }

    @Test
    fun menteInfo() = shot("mente-info") {
        com.myself.app.mente.MindInfo(
            com.myself.app.mente.mindExercise("nback"),
            com.myself.app.mente.sampleAttempts(),
            {},
        )
    }

    @Test
    fun redeVazia() = shot("rede-vazia") { rede(com.myself.app.rede.RedeUi()) }

    @Test
    fun redeLista() = shot("rede-lista") {
        rede(com.myself.app.rede.RedeUi(people = samplePeople()))
    }

    @Test
    fun redeNova() = shot("rede-nova") {
        rede(com.myself.app.rede.RedeUi(page = "editar"))
    }

    @Test
    fun redeFicha() = shot("rede-ficha") {
        val people = samplePeople()
        rede(com.myself.app.rede.RedeUi(people = people, page = "ficha", personId = people.first().id))
    }

    @Test
    fun redeMapa() = shot("rede-mapa") {
        rede(com.myself.app.rede.RedeUi(people = samplePeople(), modo = "mapa"))
    }

    @androidx.compose.runtime.Composable
    private fun rede(state: com.myself.app.rede.RedeUi) {
        com.myself.app.rede.RedeScreen(
            state, {}, {}, {}, {}, { _ -> }, {}, {}, {}, {}, {}, {},
        )
    }

    private fun samplePeople() = listOf(
        com.myself.app.rede.Person("1", "Alex Rivera", "Product at Northwind", "+1 555 010 1001", "alex@example.com", "Northwind", listOf("trabalho"), "2026-11-02", "Talked about the training plan."),
        com.myself.app.rede.Person("2", "Sam Ortiz", "Engineering at Northwind", "", "sam@example.com", "Northwind", listOf("trabalho"), "2026-10-20", ""),
        com.myself.app.rede.Person("3", "Riley Chen", "", "+1 555 010 1003", "", "Workshop", listOf("evento"), "2026-09-14", ""),
        com.myself.app.rede.Person("4", "Jordan Lee", "", "", "", "Friend", emptyList(), null, "Met at a class."),
    )

    @Test
    fun onboarding() = shot("onboarding") { OnboardingFlow({}, today = SHOT_TODAY) }

    @Test
    fun onboardingNome() = shot("onboarding-nome") { OnboardingFlow({}, OnboardingStep.Name, SHOT_TODAY) }

    @Test
    fun onboardingNomeEscrito() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Name, SHOT_TODAY) } }
        rule.onNodeWithContentDescription("Nome").performTextInput("Alex Rivera")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nome-escrito.png"))
    }

    @Test
    fun onboardingSexo() = shot("onboarding-sexo") { OnboardingFlow({}, OnboardingStep.Sex, SHOT_TODAY) }

    @Test
    fun onboardingSexoEscolhido() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Sex, SHOT_TODAY) } }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Feminino").performClick()
        rule.mainClock.advanceTimeBy(260)
        rule.onRoot().captureRoboImage(File(dir, "onboarding-sexo-escolhido.png"))
    }

    @Test
    fun onboardingNascimento() = shot("onboarding-nascimento") { OnboardingFlow({}, OnboardingStep.Birth, SHOT_TODAY) }

    @Test
    fun onboardingPeso() = shot("onboarding-peso") { OnboardingFlow({}, OnboardingStep.Weight, SHOT_TODAY) }

    @Test
    fun onboardingAltura() = shot("onboarding-altura") { OnboardingFlow({}, OnboardingStep.Height, SHOT_TODAY) }

    @Test
    fun onboardingObjetivo() = shot("onboarding-objetivo") { OnboardingFlow({}, OnboardingStep.Goal, SHOT_TODAY) }

    @Test
    fun onboardingObjetivoOutro() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Goal, SHOT_TODAY) } }
        rule.onNodeWithText("Outro").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("O teu objetivo").performTextInput("Correr uma meia maratona")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-objetivo-outro.png"))
    }

    /** A small phone (iPhone SE size): the cards scroll and the last one fades under the button. */
    @Test
    @Config(qualifiers = "w360dp-h620dp-xhdpi")
    fun onboardingObjetivoPequeno() = shot("onboarding-objetivo-pequeno") { OnboardingFlow({}, OnboardingStep.Goal, SHOT_TODAY) }

    @Test
    fun onboardingNas() = shot("onboarding-nas") { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY) }

    /** Weight typed by hand: the big number is a field and the ruler has moved to it. */
    @Test
    fun onboardingPesoEscrito() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, SHOT_TODAY) } }
        rule.onNodeWithText("70").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Peso em quilos").performTextReplacement("74,5")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-peso-escrito.png"))
    }

    @Test
    fun onboardingPesoForaDosLimites() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Weight, SHOT_TODAY) } }
        rule.onNodeWithText("escreve o peso").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Peso em quilos").performTextReplacement("250")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-peso-fora.png"))
    }

    /** Height typed by hand: the field sits on the wheel's centre row, the wheel turned to 183. */
    @Test
    fun onboardingAlturaEscrita() {
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Height, SHOT_TODAY) } }
        rule.onNodeWithText("escreve a altura").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Altura em centímetros").performTextReplacement("183")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-altura-escrita.png"))
    }

    /** DSM asked for the one-time code; three digits typed so far. */
    @Test
    fun onboardingNasCodigo() {
        val nas = FakeNas { com.myself.app.sync.NasSignIn.OtpRequired("Synology needs a one-time code.", revoked = false) }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.onNodeWithText("Ligar e começar").performClick()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Código de 6 dígitos").performTextInput("482")
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-codigo.png"))
    }

    /** Signing in: the fields are locked and the button turns. */
    @Test
    fun onboardingNasALigar() {
        val never = kotlinx.coroutines.CompletableDeferred<com.myself.app.sync.NasSignIn>()
        val nas = FakeNas { never.await() }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.onNodeWithText("Ligar e começar").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-a-ligar.png"))
    }

    @Test
    fun onboardingNasLigado() {
        val nas = FakeNas { com.myself.app.sync.NasSignIn.Success("Connected.") }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Ligar e começar").performClick()
        rule.mainClock.advanceTimeBy(700)
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-ligado.png"))
    }

    @Test
    fun onboardingNasErro() {
        val nas = FakeNas {
            com.myself.app.sync.NasSignIn.Failed("Could not reach the NAS. It is only available on home Wi-Fi or while OpenVPN is connected.", unreachable = true)
        }
        rule.setContent { HealthSyncTheme { OnboardingFlow({}, OnboardingStep.Nas, SHOT_TODAY, nas) } }
        fillNas()
        rule.onNodeWithText("Ligar e começar").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "onboarding-nas-erro.png"))
    }

    private fun fillNas() {
        rule.onNodeWithText("Endereço do NAS").performTextInput("https://nas.example.com:5001")
        rule.onNodeWithText("Utilizador DSM").performTextInput("alex")
        rule.onNodeWithText("Palavra-passe DSM").performTextInput("segredo")
        rule.waitForIdle()
    }

    @Test
    fun treinoResumo() = shot("treino-resumo") {
        val program = programById(com.myself.app.treino.GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val session = blankSession(start, 1, "GA", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 48,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, kg = 40.0, reps = 8) }) },
            )
        }
        TreinoScreen(
            state = TreinoUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "resumo", showSummary = true, session = session),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    /** Sample data only (Alex, Sam, example.com). Images land in shared/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { HealthSyncTheme(content) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")
        private val SHOT_TODAY = LocalDate.parse("2026-11-12")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
