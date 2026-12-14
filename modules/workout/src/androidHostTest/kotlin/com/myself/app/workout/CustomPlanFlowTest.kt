package com.myself.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Your plan from a fresh install to the first workout: create it, pick exercises with the filters
 * and the search, set sets, reps, time and rest, save (it is the plan at once), train and finish.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h900dp-xhdpi", application = com.myself.app.TestApp::class)
class CustomPlanFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Before
    fun setUp() {
        CustomPlanFixtures.catalog()
        CustomPlanFixtures.installGifs(app, online = true)
    }

    @After
    fun tearDown() {
        ExerciseGifs.install(null)
        CustomPlanRegistry.clear()
    }

    /** The editor's model: the same instance WorkoutScreen gets from the activity's ViewModelStore. */
    private var builder: PlanBuilderViewModel? = null

    @Composable
    private fun Host(model: WorkoutViewModel) {
        val ui by model.ui.collectAsState()
        val context = app
        builder = viewModel { PlanBuilderViewModel(context) }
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
                onPickWorkout = model::chooseWorkout,
                onOpenEditor = model::openEditor,
                onPlansChanged = model::refreshPlan,
            )
        }
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun hasCustomAction(label: String) = SemanticsMatcher("has the action \"$label\"") { node ->
        node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == label } == true
    }

    private fun SemanticsNodeInteraction.customAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        rule.runOnIdle { action.action() }
    }

    @Test
    fun createPickSaveStartAndTrain() {
        val model = WorkoutViewModel(app)
        rule.setContent { Host(model) }
        settle()

        // No plan yet → "Create plan", straight into the editor.
        rule.onNodeWithTag("no-plan-create").tap()
        assertEquals("editor", model.ui.value.page)
        rule.onNodeWithText("Your plan").assertExists()
        rule.onNodeWithTag("plan-name").assertDoesNotExist()

        // A second workout next to the "Workout A" a new plan starts with.
        rule.onNodeWithText("Workout A").assertExists()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-day"))
        rule.onNodeWithTag("add-day").tap()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasText("Workout B"))
        rule.onNodeWithText("Workout B").assertExists()

        // Workout A: chest exercises with a barbell, two ticked and added together.
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-to-Workout A"))
        rule.onNodeWithTag("add-to-Workout A").tap()
        rule.onNodeWithTag("exercise-picker").assertExists()
        rule.onNodeWithTag("filter-body").performScrollToNode(hasText("Chest"))
        rule.onNode(hasText("Chest") and hasAnyAncestor(hasTestTag("filter-body"))).tap()
        rule.onNodeWithTag("filter-equipment").performScrollToNode(hasText("Barbell"))
        rule.onNodeWithText("Barbell").tap()
        val chestWithBar = Catalog.peek()!!.search(CatalogFilter(bodyPart = "Chest", equipment = "Barbell"))
        rule.onNodeWithText("${chestWithBar.size} of 1,324 exercises").assertExists()
        rule.onNodeWithTag("catalog-search").performTextInput("bench press")
        settle()
        rule.onNodeWithContentDescription("Select Barbell bench press").tap()
        rule.onNodeWithTag("catalog-list").performScrollToNode(hasContentDescription("Select Barbell incline bench press"))
        rule.onNodeWithContentDescription("Select Barbell incline bench press").tap()
        rule.onNodeWithText("Add 2 to Workout A").assertExists()
        rule.onNodeWithTag("add-selected").tap()
        val draft = { builder!!.ui.value.draft!! }
        assertEquals(listOf("0025", "0047"), draft().days[0].items.map { it.exerciseId })

        // Sets, reps and rest of the bench press.
        rule.onNodeWithTag("item-0025").tap()
        rule.onNodeWithTag("item-sheet").assertExists()
        rule.onNodeWithContentDescription("One more set").tap()
        rule.onNodeWithTag("item-reps").performTextReplacement("6-8")
        rule.onNodeWithText("2 min").tap()
        rule.onNodeWithTag("item-note").performTextInput("Pause on the chest")
        settle()
        // The time it takes follows the dose: 4 × 6–8 with 2 min rests.
        rule.onNodeWithTag("item-preview").assertExists()
        rule.onNodeWithText("4 × 6–8 · rest 2 min").assertExists()
        rule.onNodeWithTag("item-ok").tap()
        val bench = draft().days[0].items.first()
        assertEquals(4, bench.sets)
        assertEquals("6–8", bench.reps)
        assertEquals("2 min", bench.rest)
        assertEquals("Pause on the chest", bench.note)

        // The order, with a finger: the incline press taken by its handle above the bench press…
        val order = { draft().days[0].items.map { it.exerciseId } }
        rule.onNodeWithTag("item-0047").performTouchInput {
            down(centerRight - Offset(24.dp.toPx(), 0f))
            repeat(4) { moveBy(Offset(0f, -40.dp.toPx())) }
            up()
        }
        settle()
        assertEquals(listOf("0047", "0025"), order())
        // …held, and dragged back below it.
        rule.onNodeWithTag("item-0047").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            repeat(4) { moveBy(Offset(0f, 40.dp.toPx())) }
            up()
        }
        settle()
        assertEquals(listOf("0025", "0047"), order())
        rule.onNodeWithTag("item-sheet").assertDoesNotExist()
        // Held and let go where it is, it lifts and lands again: that is not a tap, the sheet stays shut.
        rule.onNodeWithTag("item-0047").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        settle()
        assertEquals(listOf("0025", "0047"), order())
        rule.onNodeWithTag("item-sheet").assertDoesNotExist()
        // TalkBack and VoiceOver move it a place at a time.
        rule.onNode(hasCustomAction("Move Barbell bench press up")).assertDoesNotExist()
        rule.onNode(hasCustomAction("Move Barbell bench press down")).customAction("Move Barbell bench press down")
        settle()
        assertEquals(listOf("0047", "0025"), order())
        rule.onNode(hasCustomAction("Move Barbell bench press up")).customAction("Move Barbell bench press up")
        settle()
        assertEquals(listOf("0025", "0047"), order())

        // Workout B: a plank from the search, through its detail, done against the clock.
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("add-to-Workout B"))
        rule.onNodeWithTag("add-to-Workout B").tap()
        rule.onNodeWithTag("catalog-search").performTextInput("weighted front plank")
        settle()
        rule.onNodeWithTag("catalog-2135").tap()
        rule.onNodeWithTag("catalog-detail").assertExists()
        rule.onNodeWithText("Add to Workout B").assertExists()
        rule.onNodeWithTag("detail-add").tap()
        rule.onNodeWithContentDescription("Weighted front plank: already in Workout B").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("plan-editor").performScrollToNode(hasTestTag("item-2135"))
        rule.onNodeWithTag("item-2135").tap()
        rule.onNodeWithTag("item-reps").performTextReplacement("30s per side")
        rule.onNodeWithTag("item-ok").tap()
        val plank = draft().days[1].items.single()
        assertEquals("30 s per side", plank.reps)
        assertTrue(plank.toPlanExercise().timed)

        // Save: back on the Workout tab, with the plan to train from today. Nothing to start or name.
        rule.onNodeWithTag("plan-save").tap()
        val saved = CustomPlanStore(app.filesPath).live().single()
        assertEquals(PLAN_NAME, saved.name)
        assertEquals(listOf("Workout A", "Workout B"), saved.days.map { it.label })
        val ui = model.ui.value
        assertEquals(saved.id, ui.planId)
        assertEquals("list", ui.page)
        assertEquals(saved.id, WorkoutStore(app.filesPath).readActive()?.planId)
        assertTrue(ui.session.exercises.isNotEmpty())
        // Nothing done yet: the first workout is suggested, and any other is one tap away.
        assertEquals(saved.days[0].id, ui.day)

        // The workout: the Workout list reads your plan, and edits it from the top.
        rule.onNodeWithTag("workout-edit").assertExists()
        rule.onNodeWithTag("workout-choice").assertExists()
        rule.onNodeWithText("Workout B").tap()
        assertEquals(saved.days[1].id, model.ui.value.day)
        assertEquals("list", model.ui.value.page)
        assertEquals(listOf("2135"), model.ui.value.session.exercises.map { it.id })
        model.startWorkout()
        settle()
        assertEquals("exercises", model.ui.value.page)
        val session = model.ui.value.session
        assertEquals(saved.id, session.planId)
        val day = saved.days.first { it.id == session.day }
        assertEquals(day.items.map { it.exerciseId }, session.exercises.map { it.id })
        assertEquals(day.items.map { it.sets }, session.exercises.map { it.sets.size })
        session.exercises.forEachIndexed { index, exercise -> exercise.sets.indices.forEach { model.toggleSet(index, it) } }
        model.finish(false)
        settle()
        val stored = WorkoutStore(app.filesPath).list().single { it.finishedAt != null }
        assertEquals(saved.id, stored.planId)
        assertEquals(PLAN_NAME, stored.planName)
        // A timed set saves its seconds, both sides together.
        assertEquals(saved.days[1].id, day.id)
        assertEquals(60, stored.exercises.single().sets.first().seconds)
        assertNotNull(stored.finishedAt)

        // The animations of the plan were fetched for training without internet.
        rule.waitUntil(5_000) { ExerciseGifs.cache(app).readiness(saved.gifs()).complete }
    }
}
