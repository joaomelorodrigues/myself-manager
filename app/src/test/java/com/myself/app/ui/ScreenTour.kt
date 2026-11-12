package com.myself.app.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.nutri.NutriScreen
import com.myself.app.nutri.NutriUi
import com.myself.app.nutri.decodeNutriPlan
import com.myself.app.saude.SaudeScreen
import com.myself.app.saude.sampleSaude
import com.myself.app.treino.LoggedExercise
import com.myself.app.treino.LoggedSet
import com.myself.app.treino.ProgressScreen
import com.myself.app.treino.TreinoScreen
import com.myself.app.treino.TreinoSession
import com.myself.app.treino.TreinoUi
import com.myself.app.treino.blankSession
import com.myself.app.treino.nextWorkout
import com.myself.app.treino.programById
import com.myself.app.treino.weekStrip
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Sample-data tour of every main screen, written to /opt/cursor/artifacts/screenshots/after.
 * Only generic names (Alex, Sam) and example.com addresses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ScreenTour {
    @get:Rule
    val rule = createComposeRule()
    private val start = LocalDate.parse("2026-11-09")

    @Test fun hoje() = shot("01-hoje") {
        val program = programById("corpo-12")
        val day = program.days.first()
        val next = nextWorkout(program, start, start)
        val nextDay = program.days.first { it.id == next.dayId }
        HomeScreen(
            plan = program, sessionTitle = day.label, heroGif = day.exercises.first().gif,
            exerciseCount = day.exercises.size, week = weekStrip(program, start, start, emptyList()),
            nextWhen = "Hoje · ${day.label}", nextDetail = "", greeting = "Bom dia", dateLabel = "segunda, 9 de novembro",
            hoje = HojeSaude("7h12", "8 420", "142 g"),
            proxima = ProximaRefeicao("Overnight oats de skyr e frutos vermelhos", "527 kcal · 29 g", "img/overnight-oats-skyr.jpg", fasting = "16:8 · Em jejum"),
            onPlans = {}, onStart = {}, onSettings = {},
            dia = listOf(DiaLinha("Treino", false), DiaLinha("Almoço", true), DiaLinha("Jantar", false)),
        )
    }

    @Test fun treino() = shot("02-treino") {
        val program = programById("corpo-12")
        TreinoScreen(
            state = TreinoUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "lista"),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onSwap = {}, onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    @Test fun player() = shot("03-treino-player") {
        val program = programById("corpo-12")
        TreinoScreen(
            state = TreinoUi(
                planId = program.id, planName = program.name, startDate = start, date = start, page = "sessao",
                restLeft = 75, restLabel = "90 s",
                session = blankSession(start, 1, "A", false, program).let { s ->
                    s.copy(exercises = s.exercises.mapIndexed { i, e -> if (i == 0) e.copy(sets = e.sets.mapIndexed { si, set -> set.copy(done = si == 0, kg = 40.0, reps = 8) }) else e })
                },
            ),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onSwap = {}, onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    @Test fun nutricao() = shot("04-nutricao") {
        val file = listOf(File("app/src/main/assets/nutri/plano_nutricao.json"), File("src/main/assets/nutri/plano_nutricao.json")).first { it.isFile }
        NutriScreen(
            NutriUi(plan = decodeNutriPlan(file.readText()), day = "Seg", selectedDate = start, loading = false, mode = "16:8", now = java.time.LocalTime.of(9, 0)),
            {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun progresso() = shot("05-progresso") {
        val sets = listOf(LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true))
        val history = listOf(
            TreinoSession("2026-11-09", 1, "A", finishedAt = "2026-11-09T19:00:00+00:00", exercises = listOf(LoggedExercise("0043", "Agachamento", "squat", sets = sets))),
            TreinoSession("2026-11-11", 1, "B", finishedAt = "2026-11-11T19:00:00+00:00", exercises = listOf(LoggedExercise("0085", "Peso morto romeno", "rdl", sets = sets))),
            TreinoSession("2026-11-16", 2, "A", finishedAt = "2026-11-16T19:00:00+00:00", exercises = listOf(LoggedExercise("0043", "Agachamento", "squat", sets = listOf(LoggedSet(70.0, 6, true), LoggedSet(70.0, 6, true))))),
        )
        ProgressScreen(history = history, program = programById("corpo-12"), start = start)
    }

    @Test fun mais() = shot("06-mais") { MaisScreen({}, {}, {}, {}, syncNote = "NAS em dia") }

    @Test fun mente() = shot("07-mente") {
        com.myself.app.mente.MenteHub(false, com.myself.app.mente.sampleAttempts(), {}, {}, {}, {})
    }

    @Test fun menteJogo() = shot("08-mente-jogo") { com.myself.app.mente.StroopPreview() }

    @Test fun saude() = shot("09-saude") {
        val days = sampleSaude()
        SaudeScreen(days, days.last().date, loading = false, onSelect = {}, onOpen = {})
    }

    @Test fun rede() = shot("10-rede") {
        com.myself.app.rede.RedeScreen(
            com.myself.app.rede.RedeUi(people = listOf(
                com.myself.app.rede.Person("1", "Alex Rivera", "Product at Northwind", "", "alex@example.com", "Northwind", listOf("trabalho"), "2026-11-02"),
                com.myself.app.rede.Person("2", "Sam Ortiz", "Engineering", "", "sam@example.com", "Northwind", listOf("trabalho"), "2026-10-20"),
            )),
            {}, {}, {}, {}, { _ -> }, {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun definicoes() = shot("11-definicoes") {
        DefinicoesScreen(
            state = UiState(healthAvailable = true, healthStatus = "O Health Connect está pronto.", grantedCount = 18, requiredCount = 18,
                settingsComplete = true, baseUrl = "https://nas.example.com:5001", username = "alex", hasPassword = true, lastError = "NAS unreachable"),
            onSave = { _, _, _, _, _, _ -> null }, onGrant = {}, onHealthSettings = {}, onInstall = {}, onSync = {}, onBackfill = {},
            onAllHistory = {}, onAllowPast = {}, onTest = {}, onBattery = {}, onOtp = {}, onClearLog = {}, onBack = {},
        )
    }

    @Test fun onboarding() = shot("12-onboarding") { OnboardingScreen {} }

    @Test fun treinoResumo() = shot("13-treino-resumo") {
        val program = programById("corpo-12")
        val session = blankSession(start, 1, "A", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 48,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, kg = 40.0, reps = 8) }) },
            )
        }
        TreinoScreen(
            state = TreinoUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "resumo", showSummary = true, session = session, banner = "Treino guardado neste telemóvel."),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onSwap = {}, onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    @Test fun receita() = shot("14-nutricao-receita") {
        val file = listOf(File("app/src/main/assets/nutri/plano_nutricao.json"), File("src/main/assets/nutri/plano_nutricao.json")).first { it.isFile }
        NutriScreen(
            NutriUi(plan = decodeNutriPlan(file.readText()), day = "Seg", selectedDate = start, loading = false, recipeId = "overnight-oats-skyr"),
            {}, {}, { _, _ -> }, {}, {}, {}, {}, {}, {}, {},
        )
    }

    @Test fun saudeDetalhe() = shot("15-saude-sono") {
        val days = sampleSaude()
        com.myself.app.saude.SaudeDetail(com.myself.app.saude.SaudeTopic.SONO, days, days.last().date, 7, {}, {})
    }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { HealthSyncTheme(content) }
        rule.waitForIdle()
        val dir = File("/opt/cursor/artifacts/screenshots/after").apply { mkdirs() }
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }
}
