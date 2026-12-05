package com.myself.app.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDate

/** The gym plan from this week's Monday: a fresh install has no plan, and these tests train one. */
private fun android.app.Application.withGymPlan(): android.app.Application = also {
    CustomPlanFixtures.activate(this, CustomPlanFixtures.copyOf(programById(GYM_PLAN_ID)), com.myself.app.export.LisbonTime.today().mondayOfWeek())
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class WorkoutExitTest {
    @Test
    fun cancelDropsTheSessionAndDoesNotCountIt() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val model = WorkoutViewModel(app.withGymPlan())
        model.startWorkout()
        model.bumpKg(0, 0, 20.0)
        model.startRest("60 s")
        val session = model.ui.value.session
        model.cancelWorkout()
        val after = model.ui.value
        assertEquals("list", after.page)
        assertNull(after.session.finishedAt)
        assertNull(after.session.startedAt)
        assertNull(after.restLeft)
        assertFalse(canResume(after.session))
        assertFalse(workoutCounts(after.session))
        assertNull(WorkoutStore(app.filesPath).find(session.date, session.day))
    }

    @Test
    fun finishSavesTheSession() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val model = WorkoutViewModel(app.withGymPlan())
        model.startWorkout()
        model.bumpKg(0, 0, 40.0)
        val session = model.ui.value.session
        model.finish(false)
        val after = model.ui.value
        assertNotNull(after.session.finishedAt)
        assertTrue(workoutCounts(after.session))
        assertFalse(canResume(after.session))
        val stored = WorkoutStore(app.filesPath).find(session.date, session.day)
        assertNotNull(stored)
        assertNotNull(stored!!.finishedAt)
        assertEquals(40.0, stored.exercises.first().sets.first().kg)
    }

    @Test
    fun backKeepsTheSessionSoItCanResume() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val model = WorkoutViewModel(app.withGymPlan())
        model.startWorkout()
        model.bumpKg(0, 0, 15.0)
        val session = model.ui.value.session
        model.backToList()
        val parked = model.ui.value
        assertEquals("list", parked.page)
        assertNull(parked.session.finishedAt)
        assertTrue(canResume(parked.session))
        assertFalse(workoutCounts(parked.session))
        val stored = WorkoutStore(app.filesPath).find(session.date, session.day)
        assertNotNull(stored)
        assertNull(stored!!.finishedAt)
        assertEquals(15.0, stored.exercises.first().sets.first().kg)
        // Nothing ticked yet: back on the workout's exercises.
        model.resumeWorkout()
        assertEquals("exercises", model.ui.value.page)
        assertEquals(15.0, model.ui.value.session.exercises.first().sets.first().kg)
        // An exercise under way (a set done, others left): back on it.
        val index = model.ui.value.session.exercises.indexOfFirst { it.sets.size > 1 }
        model.focusExercise(index)
        model.toggleSet(index, 0)
        model.backToList()
        model.resumeWorkout()
        assertEquals("session", model.ui.value.page)
        assertEquals(index, model.ui.value.exerciseIndex)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class CancelSheetTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun cancelButtonConfirmsBeforeItCancels() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var cancelled = false
        var left = false
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "A",
                planId = program.id,
                date = start,
                session = blankSession(start, 1, "A", false, program).copy(startedAt = "2026-11-09T18:00:00Z"),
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
                    onLight = {},
                    onStopRest = {},
                    onFinish = { state = state.copy(page = "summary", session = state.session.copy(finishedAt = "now")) },
                    onBackToList = { left = true; state = state.copy(page = "list") },
                    onCancel = { cancelled = true; state = state.copy(page = "list", session = state.session.copy(startedAt = null)) },
                )
            }
        }
        // The button sits under "Finish workout", always visible while the workout runs.
        rule.onNodeWithTag("cancel-workout").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Cancel workout?").assertExists()
        rule.onNodeWithText("This workout's progress won't be saved.").assertExists()
        rule.onNodeWithText("Continue").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertFalse(cancelled)
        rule.onNodeWithTag("cancel-workout").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithTag("cancel-workout-confirm").performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(cancelled)
        assertFalse(left)
    }

    @Test
    fun finishingWithOpenSetsAsksFirst() {
        val program = programById("full-body-12")
        val start = LocalDate.parse("2026-11-09")
        var finished = 0
        val session = blankSession(start, 1, "A", false, program).copy(startedAt = "2026-11-09T18:00:00Z")
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = WorkoutUi(week = 1, day = "A", planId = program.id, date = start, session = session, page = "exercises"),
                    onStart = {},
                    onFocus = {},
                    onToggle = { _, _ -> },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onLight = {},
                    onStopRest = {},
                    onFinish = { finished++ },
                    onBackToList = {},
                )
            }
        }
        rule.onNodeWithText("Finish workout").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(0, finished)
        rule.onNodeWithText("Finish workout?").assertExists()
        rule.onNodeWithText("${openSets(session)} sets left", substring = true).assertExists()
        rule.onNodeWithText("Continue").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(0, finished)
        rule.onNodeWithText("Finish workout").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("Finish").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, finished)
    }
}
