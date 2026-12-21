package com.myself.wear.workout

import android.app.Application
import android.content.ComponentName
import android.view.ViewConfiguration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performRotaryScrollInput
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.test.core.app.ApplicationProvider
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.myself.app.wearlink.WearDay
import com.myself.app.wearlink.WearExercise
import com.myself.app.wearlink.WearPlan
import com.myself.app.wearlink.WearSet
import com.myself.wear.workout.ui.DayScreen
import com.myself.wear.workout.ui.SessionActions
import com.myself.wear.workout.ui.SessionScreen
import com.myself.wear.core.ui.WatchTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The bezel and the swipes on the workout screen, reached as in the app: from a workout's screen
 * through the swipe-to-dismiss navigation, which hands focus only to what asks for it when its
 * screen is on top.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w203dp-h203dp-small-notlong-round-watch-340dpi")
@OptIn(ExperimentalTestApi::class)
class SessionInputTest {
    @get:Rule(order = 0)
    val hostActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val bench = WearExercise(id = "0025", name = "Bench press", reps = "8–10", restSeconds = 120, sets = List(3) { WearSet(60.0, 10) })
    private val row = WearExercise(id = "0293", name = "Dumbbell row", reps = "10–12", restSeconds = 90, sets = List(3) { WearSet(22.0, 12) })
    private val day = WearDay("UA", "Workout A", exercises = listOf(bench, row))
    private val plan = WearPlan(generatedAt = "2026-11-25T08:00:00+00:00", date = "2026-11-25", planId = "my-1", days = listOf(day))
    private var current by mutableStateOf(startWorkout(plan, day, "2026-11-25", "2026-11-25T18:00:00+00:00"))

    /** One click of the Galaxy Watch's bezel: one scroll unit. */
    private val click get() = ViewConfiguration.get(ApplicationProvider.getApplicationContext()).scaledVerticalScrollFactor

    private val reps = mutableListOf<Int>()
    private var finished = 0

    private fun openTheWorkout() {
        lateinit var nav: NavHostController
        compose.setContent {
            WatchTheme {
                AppScaffold {
                    nav = rememberSwipeDismissableNavController()
                    SwipeDismissableNavHost(navController = nav, startDestination = "day") {
                        composable("day") { DayScreen(day, otherInProgress = false, onStart = {}) }
                        composable("session") {
                            SessionScreen(
                                current,
                                0L,
                                SessionActions(
                                    onReps = { reps += it },
                                    onFinish = { finished++ },
                                    onFocus = { current = current.focus(it) },
                                    // Each set straight on, without its rest.
                                    onDone = { current = current.completeSet(0L).skipRest() },
                                    onCheck = { current = current.checkExercise(it) },
                                    onUncheck = { current = current.uncheckExercise(it) },
                                    onUndoSet = { current = current.undoSet() },
                                ),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.runOnUiThread { nav.navigate("session") }
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    /** The workout opens on its list; [name] is picked there. */
    private fun openTheExercise(name: String) {
        openTheWorkout()
        compose.onNodeWithContentDescription("Tick Bench press").assertIsDisplayed()
        // The first: "One more set" names the exercise in focus too.
        compose.onAllNodesWithText(name).onFirst().performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
    }

    @Test
    fun eachClickOfTheBezelIsOneRep() {
        openTheExercise("Bench press")
        compose.onRoot().performRotaryScrollInput {
            repeat(3) { rotateToScrollVertically(click) }
        }
        compose.waitForIdle()
        assertEquals(listOf(1, 1, 1), reps)
    }

    @Test
    fun theListOpensAnyExerciseAndTheBezelWorksThere() {
        // The second exercise, without doing the first.
        openTheExercise("Dumbbell row")
        assertEquals(1, current.current)
        compose.onNodeWithText("Done").assertIsDisplayed()
        compose.onNodeWithText("Set 1/3").assertIsDisplayed()
        compose.onRoot().performRotaryScrollInput { rotateToScrollVertically(click) }
        compose.waitForIdle()
        assertEquals(listOf(1), reps)
    }

    @Test
    fun theLastSetGoesBackToTheListToPickTheNext() {
        openTheExercise("Dumbbell row")
        repeat(3) {
            compose.onNodeWithText("Done").performClick()
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
        }
        // Not on to the next exercise: back to the list, with this one ticked.
        assertEquals(1, current.current)
        compose.onNodeWithContentDescription("Dumbbell row done").assertIsDisplayed()
        compose.onNodeWithText("Bench press").assertIsDisplayed()
        // And back again to the one before, from the list.
        compose.onNodeWithText("Bench press").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.waitForIdle()
        compose.onNodeWithText("Set 1/3").assertIsDisplayed()
    }

    @Test
    fun undoOnTheSetGoesBackOneSet() {
        openTheExercise("Bench press")
        // Nothing to take back on the first set.
        compose.onNodeWithText("Undo last set").assertIsNotEnabled()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set 2/3").assertIsDisplayed()
        // Under the screen: a swipe up away, then back up with the set before.
        compose.onNodeWithText("Undo last set").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Set 1/3").assertIsDisplayed()
        compose.onNodeWithText("Done").assertIsDisplayed()
        assertEquals(listOf(false, false, false), current.exercises[0].sets.map { it.done })
    }

    @Test
    fun onTheListTheBezelMovesNoSet() {
        openTheWorkout()
        compose.onRoot().performRotaryScrollInput {
            repeat(3) { rotateToScrollVertically(click) }
        }
        compose.waitForIdle()
        assertEquals(emptyList<Int>(), reps)
    }

    @Test
    fun anExerciseIsTickedInTheList() {
        openTheWorkout()
        compose.onNodeWithContentDescription("Tick Dumbbell row").performClick()
        compose.waitForIdle()
        assertEquals(listOf(true, true, true), current.exercises[1].sets.map { it.done })
        // The list stays: you pick what comes next.
        compose.onNodeWithContentDescription("Tick Bench press").assertIsDisplayed()
        // Unticking asks first.
        compose.onNodeWithContentDescription("Dumbbell row done").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Untick?").assertIsDisplayed()
        assertEquals(listOf(true, true, true), current.exercises[1].sets.map { it.done })
    }

    @Test
    fun finishAsksFirstWhenSetsAreLeft() {
        openTheWorkout()
        // At the end of the list, above "Discard workout".
        compose.onRoot().performRotaryScrollInput { rotateToScrollVertically(3_000f) }
        compose.waitForIdle()
        compose.onNodeWithText("Finish workout").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("6 sets left. What you did is saved.").assertIsDisplayed()
        assertEquals(0, finished)
    }

    @Test
    fun turningBackTakesRepsAway() {
        openTheExercise("Bench press")
        compose.onRoot().performRotaryScrollInput {
            repeat(2) { rotateToScrollVertically(-click) }
        }
        compose.waitForIdle()
        assertEquals(listOf(-1, -1), reps)
    }
}
