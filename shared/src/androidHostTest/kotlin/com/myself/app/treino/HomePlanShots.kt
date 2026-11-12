package com.myself.app.treino

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

/**
 * Screenshots of the plan library, of every phase of both plans, and of the home plan in the
 * player. Images land in shared/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class HomePlanShots {
    @get:Rule
    val rule = createComposeRule()

    private val start = LocalDate.parse("2026-11-09")

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1100dp-xhdpi", application = android.app.Application::class)
    fun planosTodos() = shot("planos-todos") {
        PlanLibrary(activeId = GYM_PLAN_ID, onOpen = {}, onBack = {})
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1700dp-xhdpi", application = android.app.Application::class)
    fun ginasioFases() = phases(GYM_PLAN_ID, "plano-ginasio", dayLabel = "Seg")

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1700dp-xhdpi", application = android.app.Application::class)
    fun ginasioSabado() = phases(GYM_PLAN_ID, "plano-ginasio-sabado", dayLabel = "Sáb", only = listOf(0))

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1700dp-xhdpi", application = android.app.Application::class)
    fun casaFases() = phases(HOME_PLAN_ID, "plano-casa", dayLabel = "Seg")

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1900dp-xhdpi", application = android.app.Application::class)
    fun casaSabado() = phases(HOME_PLAN_ID, "plano-casa-sabado", dayLabel = "Sáb", only = listOf(0, 3))

    /** One image per phase: tap the day, then each phase chip. */
    private fun phases(id: String, name: String, dayLabel: String, only: List<Int>? = null) {
        val program = programById(id)
        rule.setContent { HealthSyncTheme { PlanDetail(program = program, active = id == GYM_PLAN_ID, onBack = {}, onStart = {}) } }
        rule.onNodeWithText(dayLabel).performClick()
        phaseWeeks(program).forEachIndexed { index, (band, weeks) ->
            if (only != null && index !in only) return@forEachIndexed
            rule.onNodeWithText(phaseChipLabel(band, weeks)).performScrollTo().performClick()
            rule.waitForIdle()
            rule.onRoot().captureRoboImage(File(dir, "$name-fase${index + 1}.png"))
        }
    }

    @Test
    fun exercicioCasa() = shot("treino-exercicio-casa") {
        val program = programById(HOME_PLAN_ID)
        val exercises = exercisesFor(program, "EB", 1)
        ExercisePreview(
            title = "${program.name} · Corpo B",
            exercises = exercises,
            doses = exercises.map { prescriptionFor(program, 1, it, light = false) },
            index = 8,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerTempo() = shot("treino-player-tempo") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "ED", false, program).let { session ->
            session.copy(
                startedAt = "2026-11-14T10:00:00Z",
                exercises = session.exercises.mapIndexed { index, exercise ->
                    when {
                        index < 2 -> exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                        index == 2 -> exercise.copy(sets = exercise.sets.mapIndexed { set, logged -> if (set == 0) logged.copy(done = true, seconds = 30) else logged })
                        else -> exercise
                    }
                },
            )
        }
        player(
            TreinoUi(
                week = 1, day = "ED", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao", exerciseIndex = 2,
                work = WorkTimer(exercise = 2, set = 1, left = 18, total = 30),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerTempoPorLado() = shot("treino-player-tempo-lado") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "EB", false, program).copy(startedAt = "2026-11-11T18:00:00Z")
        player(
            TreinoUi(
                week = 1, day = "EB", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao", exerciseIndex = 8,
                work = WorkTimer(exercise = 8, set = 0, left = 22, total = 60, sides = 2),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerAquecimento() = shot("treino-player-aquecimento") {
        val program = programById(GYM_PLAN_ID)
        val session = blankSession(start, 1, "GA", false, program).copy(startedAt = "2026-11-09T18:00:00Z")
        player(
            TreinoUi(
                week = 1, day = "GA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao",
                work = WorkTimer(exercise = 0, set = 0, left = 212, total = 300),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun playerReps() = shot("treino-player-casa") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "EA", false, program).let { session ->
            session.copy(
                startedAt = "2026-11-09T18:00:00Z",
                exercises = session.exercises.mapIndexed { index, exercise ->
                    when {
                        index < 3 -> exercise.copy(sets = exercise.sets.map { it.copy(done = true, reps = it.reps?.plus(2)) })
                        index == 3 -> exercise.copy(sets = exercise.sets.mapIndexed { set, logged -> if (set == 0) logged.copy(reps = 11, done = true) else logged })
                        else -> exercise
                    }
                },
            )
        }
        player(
            TreinoUi(
                week = 1, day = "EA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "sessao", exerciseIndex = 3, restLeft = 52, restLabel = "75 s",
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun listaCasa() = shot("treino-lista-casa") {
        val program = programById(HOME_PLAN_ID)
        player(
            TreinoUi(
                week = 9, day = "EA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 9).name, session = blankSession(start, 9, "EA", false, program), page = "lista",
            ),
        )
    }

    @Test
    fun resumoCasa() = shot("treino-resumo-casa") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "EA", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 54,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, reps = set.reps?.plus(2), seconds = if (set.reps == null) 30 else null) }) },
            )
        }
        player(TreinoUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "resumo", showSummary = true, session = session))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = android.app.Application::class)
    fun progressoCasa() = shot("progresso-casa") {
        val program = programById(HOME_PLAN_ID)
        val history = listOf(1 to "EA", 1 to "EB", 1 to "EC", 2 to "EA", 2 to "EB").mapIndexed { index, (week, day) ->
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
