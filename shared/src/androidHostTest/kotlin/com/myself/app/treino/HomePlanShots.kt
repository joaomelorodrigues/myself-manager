package com.myself.app.treino

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the at-home plans. Images land in shared/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class HomePlanShots {
    @get:Rule
    val rule = createComposeRule()

    private val start = LocalDate.parse("2026-11-09")

    @Test
    fun planosCasa() = shot("planos-casa") {
        PlanLibrary(activeId = "corpo-12", onOpen = {}, onBack = {}, initialPlace = PlanPlace.CASA)
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h2400dp-xhdpi", application = android.app.Application::class)
    fun planosTodos() = shot("planos-todos") {
        PlanLibrary(activeId = "corpo-12", onOpen = {}, onBack = {})
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun planoCasaDetalhe() = shot("plano-casa-detalhe") {
        PlanDetail(program = programById("casa-forca"), active = false, onBack = {}, onStart = {})
    }

    /** The last group of weeks: the harder versions replace the first ones. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun planoCasaDetalheFase3() {
        rule.setContent {
            HealthSyncTheme { PlanDetail(program = programById("casa-forca"), active = false, onBack = {}, onStart = {}) }
        }
        rule.onNodeWithText("Sem. 9–12").performClick()
        rule.waitForIdle()
        rule.onNodeWithTag("plan-detail-list").performScrollToIndex(3)
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "plano-casa-detalhe-fase3.png"))
    }

    @Test
    fun exercicioCasa() = shot("treino-exercicio-casa") {
        val program = programById("casa-core")
        val exercises = exercisesFor(program, "MB", 1)
        ExercisePreview(
            title = "${program.name} · Rotação e coluna",
            exercises = exercises,
            doses = exercises.map { prescriptionFor(program, 1, it, light = false) },
            index = 0,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerTempo() = shot("treino-player-tempo") {
        val program = programById("casa-hiit")
        val session = blankSession(start, 1, "HB", false, program).let { session ->
            session.copy(
                startedAt = "2026-11-09T18:00:00Z",
                exercises = session.exercises.mapIndexed { index, exercise ->
                    if (index == 0) {
                        exercise.copy(sets = exercise.sets.mapIndexed { set, logged -> if (set == 0) logged.copy(done = true, seconds = 30) else logged })
                    } else {
                        exercise
                    }
                },
            )
        }
        player(
            TreinoUi(
                week = 1, day = "HB", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao",
                work = WorkTimer(exercise = 0, set = 1, left = 18, total = 30),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerTempoPorLado() = shot("treino-player-tempo-lado") {
        val program = programById("casa-core")
        val session = blankSession(start, 1, "MB", false, program).copy(startedAt = "2026-11-10T18:00:00Z")
        player(
            TreinoUi(
                week = 1, day = "MB", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao",
                work = WorkTimer(exercise = 0, set = 0, left = 22, total = 60, sides = 2),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerReps() = shot("treino-player-casa") {
        val program = programById("casa-forca")
        val session = blankSession(start, 1, "FSA", false, program).let { session ->
            session.copy(
                startedAt = "2026-11-09T18:00:00Z",
                exercises = session.exercises.mapIndexed { index, exercise ->
                    if (index == 0) exercise.copy(sets = exercise.sets.mapIndexed { set, logged -> if (set == 0) logged.copy(reps = 11, done = true) else logged }) else exercise
                },
            )
        }
        player(
            TreinoUi(
                week = 1, day = "FSA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao", restLeft = 52, restLabel = "75 s",
            ),
        )
    }

    @Test
    fun listaCasa() = shot("treino-lista-casa") {
        val program = programById("casa-forca")
        player(
            TreinoUi(
                week = 9, day = "FIA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 9).name, session = blankSession(start, 9, "FIA", false, program), page = "lista",
            ),
        )
    }

    @Test
    fun resumoCasa() = shot("treino-resumo-casa") {
        val program = programById("casa-forca")
        val session = blankSession(start, 1, "FSA", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 41,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, reps = (set.reps ?: 0) + 2, seconds = if (set.reps == null) 30 else null) }) },
            )
        }
        player(TreinoUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "resumo", showSummary = true, session = session))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun progressoCasa() = shot("progresso-casa") {
        val program = programById("casa-forca")
        val history = listOf(1 to "FSA", 1 to "FIA", 2 to "FSA", 2 to "FIA", 2 to "FSB").mapIndexed { index, (week, day) ->
            val date = dateOf(program, start, week, day)
            blankSession(date, week, day, false, program).let { s ->
                s.copy(
                    finishedAt = "${date}T19:00:00+00:00",
                    exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, reps = set.reps?.plus(index), seconds = if (set.reps == null) 30 else null) }) },
                )
            }
        }
        ProgressScreen(history = history, program = program, start = start)
    }

    @Composable
    private fun player(state: TreinoUi) {
        TreinoScreen(
            state = state,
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

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { HealthSyncTheme(content) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
