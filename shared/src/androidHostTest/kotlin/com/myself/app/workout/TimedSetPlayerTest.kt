package com.myself.app.workout

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.myself.app.export.LisbonTime
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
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
@Config(sdk = [33], application = android.app.Application::class)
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
                session = blankSession(start, 1, "ED", false, program).copy(startedAt = "2026-11-14T10:00:00Z"),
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
                    onLight = {},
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
        rule.onNodeWithText("Polichinelos").assertExists()
        rule.onNodeWithTag("gif-credit").assertExists()
        rule.onNodeWithText("5 × 30 s · descanso 30 s").assertExists()
        rule.onAllNodesWithContentDescription("Mais kg").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onNodeWithContentDescription("Começar série 2, 30 segundos").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(2 to 1, started)
        rule.onNodeWithTag("work-bar").assertExists()
        rule.onNodeWithText("0:30").assertExists()
        rule.onNodeWithText("A contar").assertExists()

        state = state.copy(work = state.work!!.copy(left = 12))
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("0:12").assertExists()

        rule.onNodeWithContentDescription("Marcar série 1").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(2 to 0, toggled)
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
                        session = blankSession(start, 1, "GA", false, program).copy(startedAt = "2026-11-09T18:00:00Z"),
                        page = "session",
                    ),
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
        }
        rule.onNodeWithText("Bicicleta estática").assertExists()
        rule.onNodeWithText("5 min").assertExists()
        rule.onNodeWithContentDescription("Começar série 1, 5 minutos").assertExists()
        assertTrue(rule.onAllNodesWithContentDescription("Mais kg").fetchSemanticsNodes().isEmpty())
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
                        session = blankSession(start, 1, "EA", false, program).copy(startedAt = "2026-11-09T18:00:00Z"),
                        page = "session",
                        exerciseIndex = 3,
                    ),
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
        }
        rule.onNodeWithText("Flexão").assertExists()
        rule.onNodeWithText("3 × 8–12 · descanso 75 s").assertExists()
        assertTrue(rule.onAllNodesWithContentDescription("Mais kg").fetchSemanticsNodes().isEmpty())
        assertEquals(3, rule.onAllNodesWithContentDescription("Mais reps").fetchSemanticsNodes().size)
    }

    @Test
    fun countdownTicksTheSetAndStartsTheRest() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        // A plan of yours with intervals: the third exercise is done against the clock.
        val plan = CustomPlan(
            id = "meu-intervalos",
            name = "Intervalos",
            days = listOf(
                CustomDay("UF", "Força", listOf(CustomItem("0043", "Agachamento"))),
                CustomDay(
                    "UI", "Cardio e core",
                    listOf(
                        CustomItem("1001", "Aquecimento", sets = 1, reps = "5 min", rest = "—"),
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
