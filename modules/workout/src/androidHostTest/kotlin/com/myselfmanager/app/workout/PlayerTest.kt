package com.myselfmanager.app.workout

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.ImageLoader
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.myselfmanager.app.platform.hasFile
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.ExperimentalResourceApi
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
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
            assertTrue("${exercise.title} gif ${exercise.gif}", WorkoutFiles.hasFile(gifResourcePath(exercise.gif)))
            assertTrue(
                "${exercise.substitute.title} gif ${exercise.substitute.gif}",
                WorkoutFiles.hasFile(gifResourcePath(exercise.substitute.gif)),
            )
            assertTrue(hasGifAsset(exercise.gif))
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    @Test
    fun gifLoaderUsesTheAnimatedDecoder() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        // The Coil loader is private to the Android AnimatedGif (platform/PlatformUi.android.kt).
        val loaderFactory = Class.forName("com.myselfmanager.app.platform.PlatformUi_androidKt")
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
        val uri = WorkoutFiles.uri(gifResourcePath("0043-qXTaZnJ.gif"))
        assertTrue(uri, uri.endsWith("files/gifs/0043-qXTaZnJ.gif"))
    }

    @Test
    fun workoutGifComposableAsksForAnAnimation() {
        rule.setContent {
            HealthSyncTheme {
                WorkoutGif("0043-qXTaZnJ.gif", "Barbell squat", listOf("Go down to parallel."))
            }
        }
        rule.onNodeWithTag("workout-gif").assertIsDisplayed()
        rule.onNodeWithContentDescription("Animation of Barbell squat").assertIsDisplayed()
        rule.onNodeWithTag("workout-gif-fallback").assertDoesNotExist()
    }

    @Test
    fun missingGifShowsTheCueInsteadOfAStill() {
        rule.setContent {
            HealthSyncTheme {
                WorkoutGif("does-not-exist.gif", "Made up", listOf("Feet apart.", "Go down slowly."))
            }
        }
        rule.onNodeWithTag("workout-gif-fallback").assertIsDisplayed()
        rule.onNodeWithText("No video for this exercise.").assertIsDisplayed()
        rule.onNodeWithText("· Feet apart.").assertIsDisplayed()
        rule.onNodeWithTag("workout-gif").assertDoesNotExist()
    }

    @Test
    fun tickingEverySetCompletesTheExerciseAndGoesBackToTheList() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", program),
                page = "session",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = state,
                    onStart = {},
                    onFocus = { state = state.copy(exerciseIndex = it, page = "session") },
                    onToggle = { exercise, set ->
                        val before = state.session
                        val after = toggleSetIn(before, exercise, set)
                        state = state.copy(session = after, page = if (completedBy(before, after, exercise, set)) "exercises" else state.page)
                    },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                )
            }
        }
        rule.onNodeWithText("Barbell squat").assertExists()
        val sets = state.session.exercises.first().sets.size
        assertTrue(sets > 0)
        // As on the watch: one set at a time, each with Done.
        repeat(sets) { index ->
            rule.onNodeWithText("Set ${index + 1} of $sets").assertExists()
            rule.onNodeWithTag("main-action").assertTextContains("Done")
                .performSemanticsAction(SemanticsActions.OnClick)
            Snapshot.sendApplyNotifications()
            rule.waitForIdle()
        }
        assertEquals(
            List(sets) { true },
            state.session.exercises.first().sets.map { it.done },
        )
        // Not on to the next exercise: back to the list, with the squat ticked, to pick any other.
        assertEquals("exercises", state.page)
        assertEquals(0, state.exerciseIndex)
        rule.onNodeWithContentDescription("Barbell squat done").assertExists()
        rule.onNodeWithText("Finish workout").assertExists()
        rule.onNodeWithText("Dead bug").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(5, state.exerciseIndex)
        rule.onNodeWithText("Exercise 6 of 6 · 1 done").assertExists()
    }

    @Test
    fun undoTakesBackOneSetAtATimeAndCancelLeavesTheExerciseOut() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var undone = 0
        var leftOut = 0
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", program).let { s -> toggleSetIn(s, 0, 0) }.copy(startedAt = "2026-11-09T18:00:00Z"),
                page = "session",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = state,
                    onStart = {},
                    onFocus = {},
                    onToggle = { _, _ -> },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                    onUndoSet = {
                        undone++
                        state = state.copy(session = withLastSetUndone(state.session, state.exerciseIndex))
                    },
                    onLeaveOut = {
                        leftOut++
                        state = state.copy(session = withExerciseLeftOut(state.session, state.exerciseIndex), page = "exercises")
                    },
                )
            }
        }
        val sets = state.session.exercises.first().sets.size
        rule.onNodeWithText("Set 2 of $sets").assertExists()
        val mainAt = rule.onNodeWithTag("main-action").fetchSemanticsNode().positionInRoot
        rule.onNodeWithText("Undo last set").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(1, undone)
        rule.onNodeWithText("Set 1 of $sets").assertExists()
        // Nothing left to take back; the main button stays where it was.
        rule.onNodeWithText("Undo last set").assertDoesNotExist()
        assertEquals(mainAt, rule.onNodeWithTag("main-action").fetchSemanticsNode().positionInRoot)

        // Cancel is in More, and asks first.
        rule.onNodeWithText("Cancel exercise").assertDoesNotExist()
        rule.onNodeWithText("More").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Cancel exercise").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Cancel exercise?").assertExists()
        assertEquals(0, leftOut)
        rule.onNodeWithTag("cancel-exercise-confirm").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(1, leftOut)
        assertEquals("exercises", state.page)
        rule.onNodeWithText("Left out · 0 of $sets sets").assertExists()
    }

    @Test
    fun theRestShowsOnTheExerciseWithSkip() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var skipped = false
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = WorkoutUi(
                        week = 1,
                        day = "A",
                        planId = program.id,
                        date = start,
                        session = blankSession(start, 1, "A", program).let { s -> toggleSetIn(s, 0, 0) }.copy(startedAt = "2026-11-09T18:00:00Z"),
                        page = "session",
                        restLeft = 74,
                        restLabel = "2 min",
                    ),
                    onStart = {},
                    onFocus = {},
                    onToggle = { _, _ -> },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onStopRest = { skipped = true },
                    onFinish = {},
                    onBackToList = {},
                )
            }
        }
        rule.onNodeWithTag("rest-card").assertExists()
        rule.onNodeWithText("1:14").assertExists()
        rule.onNodeWithTag("main-action").assertTextContains("Skip rest").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(skipped)
    }

    @Test
    fun anExerciseIsTickedWholeFromTheListAndUntickedAfterAsking() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", program).copy(startedAt = "2026-11-09T18:00:00Z"),
                page = "exercises",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = state,
                    onStart = {},
                    onFocus = {},
                    onToggle = { _, _ -> },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                    onCheck = { state = state.copy(session = withExerciseChecked(state.session, it, null)) },
                    onUncheck = { state = state.copy(session = withExerciseUnchecked(state.session, it)) },
                )
            }
        }
        rule.onNodeWithContentDescription("Tick Barbell bench press").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertTrue(state.session.exercises[1].sets.all { it.done })
        rule.onNodeWithText("1 of 6 exercises done").assertExists()
        // Unticking asks first.
        rule.onNodeWithContentDescription("Barbell bench press done").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Untick Barbell bench press?").assertExists()
        assertTrue(state.session.exercises[1].sets.all { it.done })
        rule.onNodeWithText("Untick").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertTrue(state.session.exercises[1].sets.none { it.done })
    }

    @Test
    fun theMainButtonStaysPutWhateverTheNumberOfSets() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", program),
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
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                )
            }
        }
        val sets = state.session.exercises.map { it.sets.size }
        assertTrue("squat and dead bug differ in sets: $sets", sets.first() != sets.last())
        val before = rule.onNodeWithTag("main-action").getUnclippedBoundsInRoot()
        state = state.copy(exerciseIndex = 5)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Exercise 6 of 6 · 0 done").assertExists()
        assertEquals(before, rule.onNodeWithTag("main-action").getUnclippedBoundsInRoot())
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
                    onStopRest = model::stopRest,
                    onFinish = model::finish,
                    onBackToList = model::backToList,
                    onAddSet = model::addSet,
                    onExercises = model::showExercises,
                    onCheck = model::checkExercise,
                    onUncheck = model::uncheckExercise,
                    onCancel = model::cancelWorkout,
                )
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class PlayerRotationTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    @Test
    fun kgSurvivesRotation() {
        // A copy of the gym plan, nothing done yet: the suggested workout is Workout A, whatever today is.
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val monday = com.myselfmanager.app.export.LisbonTime.today().mondayOfWeek().plusDays(14)
        CustomPlanFixtures.activate(app, CustomPlanFixtures.copyOf(programById(GYM_PLAN_ID)), monday)
        var controller = Robolectric.buildActivity(PlayerHostActivity::class.java).setup()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Start workout").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        // The workout's exercises: past the warm-up, to the squat.
        rule.onNodeWithText("Barbell squat").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithContentDescription("Increase kg").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("2.5").assertExists()
        controller = controller.recreate()
        rule.waitForIdle()
        rule.onNodeWithText("2.5").assertExists()
    }
}
