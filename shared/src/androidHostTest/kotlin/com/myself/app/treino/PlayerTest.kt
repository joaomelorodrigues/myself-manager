package com.myself.app.treino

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
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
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
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class)
class PlayerTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun everyPlanExerciseHasAGifAsset() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val files = context.assets.list("gifs")!!.toSet()
        PROGRAMS.flatMap { it.days }.flatMap { it.exercises }.forEach { exercise ->
            assertTrue("${exercise.pt} gif ${exercise.gif}", exercise.gif in files)
            assertTrue("${exercise.substitute.pt} gif ${exercise.substitute.gif}", exercise.substitute.gif in files)
            assertTrue(hasGifAsset(context, exercise.gif))
        }
    }

    @Test
    fun gifLoaderUsesTheAnimatedDecoder() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val factories = gifImageLoader(context).components.decoderFactories
        if (Build.VERSION.SDK_INT >= 28) {
            assertTrue(factories.any { it is ImageDecoderDecoder.Factory })
            assertFalse(factories.any { it is GifDecoder.Factory })
        } else {
            assertTrue(factories.any { it is GifDecoder.Factory })
        }
        val request = gifRequest(context, "0043-qXTaZnJ.gif")
        assertEquals("file:///android_asset/gifs/0043-qXTaZnJ.gif", request.data)
        assertFalse(request.allowHardware)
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
        val program = programById("corpo-12")
        val start = LocalDate.parse("2026-11-09")
        var state by mutableStateOf(
            TreinoUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", false, program),
                page = "sessao",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                TreinoScreen(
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
                    onSwap = {},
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
}

class PlayerHostActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val model: TreinoViewModel = viewModel()
            val ui by model.ui.collectAsState()
            HealthSyncTheme {
                TreinoScreen(
                    state = ui,
                    onStart = model::comecar,
                    onFocus = model::focar,
                    onToggle = model::toggleSet,
                    onBumpKg = model::bumpKg,
                    onBumpReps = model::bumpReps,
                    onSwap = model::swap,
                    onLight = model::setLight,
                    onStopRest = model::stopRest,
                    onFinish = model::finish,
                    onBackToList = model::voltarLista,
                    onAddSet = model::adicionarSerie,
                    onSkip = model::saltar,
                    onCancel = model::cancelar,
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
        var controller = Robolectric.buildActivity(PlayerHostActivity::class.java).setup()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Começar treino").performSemanticsAction(SemanticsActions.OnClick)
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
