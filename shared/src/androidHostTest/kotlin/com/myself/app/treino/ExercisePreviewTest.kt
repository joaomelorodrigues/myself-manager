package com.myself.app.treino

import androidx.activity.ComponentActivity
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Plans and today's session can be looked through without starting a workout. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class)
class ExercisePreviewTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val program = programById("corpo-12")
    private val start = LocalDate.parse("2026-11-09")

    @Test
    fun planExerciseOpensReadOnlyAndBackClosesItFirst() {
        var leftPlan = false
        var started = false
        rule.setContent {
            HealthSyncTheme {
                PlanDetail(program = program, active = false, onBack = { leftPlan = true }, onStart = { started = true })
            }
        }
        // The list is lazy: bring the second exercise (after the hero, the facts and the day chips) on screen.
        rule.onNodeWithTag("plan-detail-list").performScrollToIndex(4)
        rule.onNodeWithText("Supino com barra").tap()
        rule.onNodeWithTag("exercise-preview").assertIsDisplayed()
        rule.onNodeWithText("Exercício 2 de 6").assertIsDisplayed()
        rule.onNodeWithContentDescription("Animação de Supino com barra").assertExists()
        rule.onNodeWithText("Como fazer").assertExists()
        planExercise(DayKey.A, "0025")!!.steps.forEach { step -> rule.onNodeWithText(step).assertExists() }
        rule.onNodeWithText("3 × 8–10").assertExists()
        rule.onNodeWithText("Descanso 2 min").assertExists()

        rule.onNodeWithContentDescription("Ir para Dead bug").tap()
        rule.onNodeWithText("Exercício 6 de 6").assertExists()
        planExercise(DayKey.A, "0276")!!.steps.forEach { step -> rule.onNodeWithText(step).assertExists() }

        back()
        rule.onNodeWithTag("exercise-preview").assertDoesNotExist()
        rule.onNodeWithText("Treinos").assertExists()
        assertFalse(leftPlan)
        assertFalse(started)
    }

    @Test
    fun dayChipsStayPinnedWhileTheListScrolls() {
        rule.setContent {
            HealthSyncTheme {
                PlanDetail(program = program, active = false, onBack = {}, onStart = {})
            }
        }
        val listTop = rule.onNodeWithTag("plan-detail-list").getUnclippedBoundsInRoot().top
        rule.onNodeWithTag("plan-detail-list").performScrollToIndex(9)
        rule.waitForIdle()
        rule.onNodeWithTag("plan-days").assertIsDisplayed()
        assertEquals(listTop, rule.onNodeWithTag("plan-days").getUnclippedBoundsInRoot().top)
        rule.onNodeWithText("Treino C").tap()
        rule.onNodeWithTag("plan-days").assertIsDisplayed()
        rule.onNodeWithText("Leg press 45°").assertIsDisplayed()
    }

    @Test
    fun todaysSessionCanBeBrowsedWithoutStartingIt() {
        var started = false
        rule.setContent {
            HealthSyncTheme {
                TreinoScreen(
                    state = TreinoUi(
                        week = 1,
                        day = "A",
                        planId = program.id,
                        date = start,
                        session = blankSession(start, 1, "A", false, program),
                        page = "lista",
                    ),
                    onStart = { started = true },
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
        }
        rule.onNodeWithText("Ver exercícios").tap()
        rule.onNodeWithText("Exercício 1 de 6").assertExists()
        planExercise(DayKey.A, "0043")!!.steps.forEach { step -> rule.onNodeWithText(step).assertExists() }
        back()
        rule.onNodeWithTag("exercise-preview").assertDoesNotExist()

        rule.onNodeWithText("Elevação lateral").tap()
        rule.onNodeWithText("Exercício 4 de 6").assertExists()
        rule.onNodeWithText("Como fazer").assertExists()
        rule.onNodeWithContentDescription("Fechar").tap()
        rule.onNodeWithText("Começar").assertExists()
        assertFalse(started)
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    private fun back() {
        rule.runOnIdle { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.waitForIdle()
    }
}
