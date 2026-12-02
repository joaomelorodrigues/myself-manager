package com.myself.app.workout

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.myself.app.platform.bundledFileExists
import com.myself.app.platform.filesPath
import com.myself.app.platform.plusDays
import com.myself.app.resources.Res
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.ExperimentalResourceApi

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class)
class PlayerTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everyPlanExerciseHasAGifAsset() {
        // Every phase of every day of both plans, and of the retired plans that old sessions still name.
        val exercises = ALL_PROGRAMS.flatMap { it.days }.flatMap { it.allExercises() }
        assertTrue(exercises.distinctBy { it.id }.size > 170)
        assertTrue(PROGRAMS.flatMap { it.days }.flatMap { it.allExercises() }.distinctBy { it.id }.size > 90)
        exercises.forEach { exercise ->
            assertTrue("${exercise.pt} gif ${exercise.gif}", bundledFileExists(gifResourcePath(exercise.gif)))
            assertTrue(
                "${exercise.substitute.pt} gif ${exercise.substitute.gif}",
                bundledFileExists(gifResourcePath(exercise.substitute.gif)),
            )
            assertTrue(hasGifAsset(exercise.gif))
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun gifLoaderUsesTheAnimatedDecoder() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // The Coil loader is private to the Android AnimatedGif (platform/PlatformUi.android.kt).
        val loaderFactory = Class.forName("com.myself.app.platform.PlatformUi_androidKt")
            .getDeclaredMethod("gifImageLoader", android.content.Context::class.java)
            .apply { isAccessible = true }
        val loader = loaderFactory.invoke(null, context) as ImageLoader
        val factories = loader.components.decoderFactories
        if (Build.VERSION.SDK_INT >= 28) {
            assertTrue(factories.any { it is ImageDecoderDecoder.Factory })
            assertFalse(factories.any { it is GifDecoder.Factory })
        } else {
            assertTrue(factories.any { it is GifDecoder.Factory })
        }
        assertEquals("files/gifs/0043-qXTaZnJ.gif", gifResourcePath("0043-qXTaZnJ.gif"))
        val uri = Res.getUri(gifResourcePath("0043-qXTaZnJ.gif"))
        assertTrue(uri, uri.endsWith("files/gifs/0043-qXTaZnJ.gif"))
    }

    @Test
    fun workoutGifComposableAsksForAnAnimation() {
        rule.setContent {
            HealthSyncTheme {
                WorkoutGif("0043-qXTaZnJ.gif", "Agachamento com barra", listOf("Desce até paralelo."))
            }
        }
        rule.onNodeWithTag("workout-gif").assertIsDisplayed()
        rule.onNodeWithContentDescription("Animação de Agachamento com barra").assertIsDisplayed()
        rule.onNodeWithTag("workout-gif-fallback").assertDoesNotExist()
    }

    @Test
    fun missingGifShowsTheCueInsteadOfAStill() {
        rule.setContent {
            HealthSyncTheme {
                WorkoutGif("nao-existe.gif", "Inventado", listOf("Pés afastados.", "Desce devagar."))
            }
        }
        rule.onNodeWithTag("workout-gif-fallback").assertIsDisplayed()
        rule.onNodeWithText("Sem vídeo deste exercício.").assertIsDisplayed()
        rule.onNodeWithText("· Pés afastados.").assertIsDisplayed()
        rule.onNodeWithTag("workout-gif").assertDoesNotExist()
    }

    @Test
    fun tickingEverySetCompletesTheExerciseAndAdvances() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", false, program),
                page = "session",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = state,
                    onStart = {},
                    onFocus = { state = state.copy(exerciseIndex = it) },
                    onToggle = { exercise, set ->
                        val before = state.session
                        val after = toggleSetIn(before, exercise, set)
                        state = state.copy(
                            session = after,
                            exerciseIndex = focusAfterToggle(before, after, exercise, set, state.exerciseIndex),
                        )
                    },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onLight = {},
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                )
            }
        }
        rule.onNodeWithText("Agachamento com barra").assertExists()
        val sets = state.session.exercises.first().sets.size
        assertTrue(sets > 0)
        repeat(sets) { index ->
            rule.onNodeWithContentDescription("Marcar série ${index + 1}")
                .performSemanticsAction(SemanticsActions.OnClick)
            Snapshot.sendApplyNotifications()
            rule.waitForIdle()
        }
        assertEquals(
            List(sets) { true },
            state.session.exercises.first().sets.map { it.done },
        )
        assertEquals(1, state.exerciseIndex)
        rule.onNodeWithText("Supino com barra").assertExists()
    }

    @Test
    fun exercisePillsStayPutWhateverTheNumberOfSets() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", false, program),
                page = "session",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = state,
                    onStart = {},
                    onFocus = { state = state.copy(exerciseIndex = it) },
                    onToggle = { _, _ -> },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onLight = {},
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                )
            }
        }
        val sets = state.session.exercises.map { it.sets.size }
        assertTrue("squat and dead bug differ in sets: $sets", sets.first() != sets.last())
        val before = rule.onNodeWithTag("exercise-pager").getUnclippedBoundsInRoot()
        rule.onNodeWithContentDescription("Ir para Dead bug").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Exercício 6 de 6").assertExists()
        assertEquals(before, rule.onNodeWithTag("exercise-pager").getUnclippedBoundsInRoot())
    }
}

class PlayerHostActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val app = applicationContext
            val model: WorkoutViewModel = viewModel { WorkoutViewModel(app) }
            val ui by model.ui.collectAsState()
            HealthSyncTheme {
                WorkoutScreen(
                    state = ui,
                    onStart = model::startWorkout,
                    onFocus = model::focusExercise,
                    onToggle = model::toggleSet,
                    onBumpKg = model::bumpKg,
                    onBumpReps = model::bumpReps,
                    onLight = model::setLight,
                    onStopRest = model::stopRest,
                    onFinish = model::finish,
                    onBackToList = model::backToList,
                    onAddSet = model::addSet,
                    onSkip = model::skipExercise,
                    onCancel = model::cancelWorkout,
                )
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class)
class PlayerRotationTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun kgSurvivesRotation() {
        // A copy of the gym plan, nothing done yet: the suggested workout is Treino A, whatever today is.
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val monday = com.myself.app.export.LisbonTime.today().mondayOfWeek().plusDays(14)
        CustomPlanFixtures.activate(app, CustomPlanFixtures.copyOf(programById(GYM_PLAN_ID)), monday)
        var controller = Robolectric.buildActivity(PlayerHostActivity::class.java).setup()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Começar treino").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        // Past the warm-up, to the squat.
        rule.onNodeWithContentDescription("Ir para Agachamento com barra").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onAllNodesWithContentDescription("Mais kg")[0].performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("2,5").assertExists()
        controller = controller.recreate()
        rule.waitForIdle()
        rule.onNodeWithText("2,5").assertExists()
    }
}
