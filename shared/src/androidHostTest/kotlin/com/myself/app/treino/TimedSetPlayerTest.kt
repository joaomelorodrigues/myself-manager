package com.myself.app.treino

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
        val program = programById("casa-hiit")
        var started: Pair<Int, Int>? = null
        var toggled: Pair<Int, Int>? = null
        var state by mutableStateOf(
            TreinoUi(
                week = 1,
                day = "HB",
                planId = program.id,
                planName = program.name,
                date = start,
                session = blankSession(start, 1, "HB", false, program).copy(startedAt = "2026-11-09T18:00:00Z"),
                page = "sessao",
            ),
        )
        rule.setContent {
            HealthSyncTheme {
                TreinoScreen(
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
        rule.onNodeWithText("Burpee").assertExists()
        rule.onNodeWithTag("gif-credit").assertExists()
        rule.onNodeWithText("4 × 30 s · descanso 30 s").assertExists()
        rule.onAllNodesWithContentDescription("Mais kg").fetchSemanticsNodes().let { assertTrue(it.isEmpty()) }
        rule.onNodeWithContentDescription("Começar série 2, 30 segundos").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        assertEquals(0 to 1, started)
        rule.onNodeWithTag("work-bar").assertExists()
        rule.onNodeWithText("0:30").assertExists()
        rule.onNodeWithText("A contar").assertExists()

        state = state.copy(work = state.work!!.copy(left = 12))
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onNodeWithText("0:12").assertExists()

        rule.onNodeWithContentDescription("Marcar série 1").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0 to 0, toggled)
    }

    @Test
    fun repSetsAtHomeHaveRepsButNoKg() {
        val program = programById("casa-forca")
        rule.setContent {
            HealthSyncTheme {
                TreinoScreen(
                    state = TreinoUi(
                        week = 1,
                        day = "FSA",
                        planId = program.id,
                        date = start,
                        session = blankSession(start, 1, "FSA", false, program).copy(startedAt = "2026-11-09T18:00:00Z"),
                        page = "sessao",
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
        rule.onNodeWithText("4 × 8–12 · descanso 75 s").assertExists()
        assertTrue(rule.onAllNodesWithContentDescription("Mais kg").fetchSemanticsNodes().isEmpty())
        assertEquals(4, rule.onAllNodesWithContentDescription("Mais reps").fetchSemanticsNodes().size)
    }

    @Test
    fun countdownTicksTheSetAndStartsTheRest() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        TreinoStore(app.filesPath).writeActive(ActivePlan("casa-hiit", LisbonTime.today().toString()))
        val model = TreinoViewModel(app)
        model.comecar()
        assertEquals("casa-hiit", model.ui.value.planId)
        assertEquals(1, model.ui.value.week)
        model.startWork(0, 0)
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
        val set = after.session.exercises.first().sets.first()
        assertTrue(set.done)
        assertEquals(30, set.seconds)
        assertNotNull(after.restLeft)

        // A countdown stopped early does not tick the set.
        model.stopRest()
        model.startWork(0, 1)
        ShadowLooper.idleMainLooper(5, TimeUnit.SECONDS)
        model.stopWork()
        assertNull(model.ui.value.work)
        assertFalse(model.ui.value.session.exercises.first().sets[1].done)

        // Unticking a timed set forgets its seconds.
        model.toggleSet(0, 0)
        assertNull(model.ui.value.session.exercises.first().sets.first().seconds)
        model.finish(false)
    }
}
