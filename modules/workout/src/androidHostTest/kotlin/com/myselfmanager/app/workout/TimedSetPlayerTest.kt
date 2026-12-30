package com.myselfmanager.app.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.util.concurrent.TimeUnit
import kotlinx.datetime.LocalDate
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/** The player for plans done at home: timed sets count down, rep sets have no kg. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class TimedSetPlayerTest {
    @get:Rule
    val rule = createComposeRule()

    private val start = LocalDate.parse("2026-11-09")

    @Test
    fun timedSetShowsItsSecondsAndStartsTheCountdown() {
        val program = programById(HOME_PLAN_ID)
        var started: Pair<Int, Int>? = null
        var toggled: Pair<Int, Int>? = null
        var state by mutableStateOf(
            WorkoutUi(
                week = 1,
                day = "ED",
                planId = program.id,
                planName = program.name,
                date = start,
                session = blankSession(start, 1, "ED", program).copy(startedAt = "2026-11-14T10:00:00Z"),
                page = "session",
                exerciseIndex = 2,
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = state,
                    onStart = {},
                    onFocus = { state = state.copy(exerciseIndex = it) },
                    onToggle = { exercise, set -> toggled = exercise to set },
                    onBumpKg = { _, _, _ -> },
                    onBumpReps = { _, _, _ -> },
                    onStopRest = {},
                    onFinish = {},
                    onBackToList = {},
                    onStartWork = { exercise, set ->
                        started = exercise to set
                        state = state.copy(work = WorkTimer(exercise, set, left = 30, total = 30))
                    },
                )
            }
        }
        rule.onNodeWithText("Jumping jacks").assertExists()
        rule.onNodeWithTag("gif-credit").assertExists()
        rule.onNodeWithText("5 × 30 s · rest 30 s").assertExists()
        rule.onAllNodesWithContentDescription("Increase kg").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onNodeWithContentDescription("Set 1 of 5, 30 seconds").assertExists()
        rule.onNodeWithTag("main-action").assertTextContains("Start").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(2 to 0, started)
        rule.onNodeWithText("0:30").assertExists()
        // Counting: the main button pauses it.
        rule.onNodeWithTag("main-action").assertTextContains("Pause")

        state = state.copy(work = state.work!!.copy(left = 12, paused = true))
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("0:12").assertExists()
        rule.onNodeWithTag("main-action").assertTextContains("Continue")
        // A timed set is ticked by its countdown, never with Done.
        assertNull(toggled)
    }

    @Test
    fun warmUpCountsDownItsMinutes() {
        val program = programById(GYM_PLAN_ID)
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = WorkoutUi(
                        week = 1,
                        day = "GA",
                        planId = program.id,
                        date = start,
                        session = blankSession(start, 1, "GA", program).copy(startedAt = "2026-11-09T18:00:00Z"),
                        page = "session",
                    ),
                    onStart = {},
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
        rule.onNodeWithText("Stationary bike").assertExists()
        rule.onNodeWithText("5 min").assertExists()
        rule.onNodeWithContentDescription("Set 1 of 1, 5 minutes").assertExists()
        rule.onNodeWithTag("main-action").assertTextContains("Start")
        assertTrue(rule.onAllNodesWithContentDescription("Increase kg").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun repSetsAtHomeHaveRepsButNoKg() {
        val program = programById(HOME_PLAN_ID)
        rule.setContent {
            HealthSyncTheme {
                WorkoutScreen(
                    state = WorkoutUi(
                        week = 1,
                        day = "EA",
                        planId = program.id,
                        date = start,
                        session = blankSession(start, 1, "EA", program).copy(startedAt = "2026-11-09T18:00:00Z"),
                        page = "session",
                        exerciseIndex = 3,
                    ),
                    onStart = {},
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
        rule.onNodeWithText("Push-up").assertExists()
        rule.onNodeWithText("3 × 8–12 · rest 75 s").assertExists()
        assertTrue(rule.onAllNodesWithContentDescription("Increase kg").fetchSemanticsNodes().isEmpty())
        // One set at a time: the next one's reps.
        assertEquals(1, rule.onAllNodesWithContentDescription("Increase reps").fetchSemanticsNodes().size)
        rule.onNodeWithText("Set 1 of 3").assertExists()
    }

    @Test
    fun countdownTicksTheSetAndStartsTheRest() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        // A plan of yours with intervals: the third exercise is done against the clock.
        val plan = CustomPlan(
            id = "my-intervals",
            name = "Intervals",
            days = listOf(
                CustomDay("UF", "Strength", listOf(CustomItem("0043", "Squat"))),
                CustomDay(
                    "UI", "Cardio and core",
                    listOf(
                        CustomItem("1001", "Warm-up", sets = 1, reps = "5 min", rest = "—"),
                        CustomItem("1002", "Walk out", sets = 2, reps = "8", rest = "30 s"),
                        CustomItem("3220", "Jumping jacks", sets = 3, reps = "30 s", rest = "30 s"),
                    ),
                ),
            ),
        )
        CustomPlanStore(app.filesPath).save(plan)
        WorkoutStore(app.filesPath).writeActive(ActivePlan(plan.id, LisbonTime.today().toString()))
        val model = WorkoutViewModel(app)
        assertEquals(plan.id, model.ui.value.planId)
        model.chooseWorkout("UI")
        assertEquals("UI", model.ui.value.day)
        assertEquals(1, model.ui.value.week)
        // Exercise 3: jumping jacks, 30 s on and 30 s rest.
        model.startWork(2, 0)
        val work = model.ui.value.work
        assertNotNull(work)
        assertEquals(30, work!!.total)

        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS)
        assertEquals(20, model.ui.value.work?.left)
        model.pauseWork()
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS)
        assertEquals(20, model.ui.value.work?.left)
        assertTrue(model.ui.value.work!!.paused)
        model.pauseWork()
        ShadowLooper.idleMainLooper(21, TimeUnit.SECONDS)

        val after = model.ui.value
        assertNull(after.work)
        val set = after.session.exercises[2].sets.first()
        assertTrue(set.done)
        assertEquals(30, set.seconds)
        assertNotNull(after.restLeft)

        // A countdown stopped early does not tick the set.
        model.stopRest()
        model.startWork(2, 1)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        model.stopWork()
        assertNull(model.ui.value.work)
        assertFalse(model.ui.value.session.exercises[2].sets[1].done)

        // Unticking a timed set forgets its seconds.
        model.toggleSet(2, 0)
        assertNull(model.ui.value.session.exercises[2].sets.first().seconds)
        model.finish(false)
    }
}
