package com.myselfmanager.app.workout

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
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
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class ExercisePreviewTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val program = programById("full-body-12")
    private val start = LocalDate.parse("2026-11-09")

    @Composable
    private fun UserList(onStart: () -> Unit = {}) {
        HealthSyncTheme {
            WorkoutScreen(
                state = WorkoutUi(
                    week = 1,
                    day = "A",
                    planId = program.id,
                    date = start,
                    session = blankSession(start, 1, "A", program),
                    page = "list",
                ),
                onStart = onStart,
                onFocus = {},
                onToggle = { _, _ -> },
                onBumpKg = { _, _, _ -> },
                onBumpReps = { _, _, _ -> },
                onStopRest = {},
                onFinish = {},
                onBackToList = {},
            )
        }
    }

    @Test
    fun planExerciseOpensReadOnlyAndBackClosesItFirst() {
        var started = false
        rule.setContent { UserList(onStart = { started = true }) }
        rule.onNodeWithText("Barbell bench press").tap()
        rule.onNodeWithTag("exercise-preview").assertIsDisplayed()
        rule.onNodeWithText("Exercise 2 of 6").assertIsDisplayed()
        rule.onNodeWithContentDescription("Animation of Barbell bench press").assertExists()
        rule.onNodeWithText("How to do it").assertExists()
        planExercise(DayKey.A, "0025")!!.steps.forEach { step -> rule.onNodeWithText(step).assertExists() }
        rule.onNodeWithText("3 × 8–10 · rest 2 min").assertExists()
        rule.onNodeWithText("Barbell · effort 6–7 of 10").assertExists()

        rule.onNodeWithContentDescription("Go to Dead bug").tap()
        rule.onNodeWithText("Exercise 6 of 6").assertExists()
        planExercise(DayKey.A, "0276")!!.steps.forEach { step -> rule.onNodeWithText(step).assertExists() }

        back()
        rule.onNodeWithTag("exercise-preview").assertDoesNotExist()
        rule.onNodeWithText("Exercises").assertExists()
        assertFalse(started)
    }

    @Test
    fun todaysSessionCanBeBrowsedWithoutStartingIt() {
        var started = false
        rule.setContent { UserList(onStart = { started = true }) }
        rule.onNodeWithText(planExercise(DayKey.A, "0043")!!.title).tap()
        rule.onNodeWithText("Exercise 1 of 6").assertExists()
        planExercise(DayKey.A, "0043")!!.steps.forEach { step -> rule.onNodeWithText(step).assertExists() }
        back()
        rule.onNodeWithTag("exercise-preview").assertDoesNotExist()

        rule.onNodeWithText("Lateral raise").tap()
        rule.onNodeWithText("Exercise 4 of 6").assertExists()
        rule.onNodeWithText("How to do it").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Start").assertExists()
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
