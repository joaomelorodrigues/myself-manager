package com.myselfmanager.wear.workout

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.wear.compose.material3.AppScaffold
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.wearlink.WearDay
import com.myselfmanager.app.wearlink.WearExercise
import com.myselfmanager.app.wearlink.WearPlan
import com.myselfmanager.app.wearlink.WearSet
import com.myselfmanager.wear.workout.ui.DayScreen
import com.myselfmanager.wear.workout.ui.ExerciseScreen
import com.myselfmanager.wear.workout.ui.ExercisesScreen
import com.myselfmanager.wear.workout.ui.HomeScreen
import com.myselfmanager.wear.workout.ui.SessionActions
import com.myselfmanager.wear.workout.ui.SessionScreen
import com.myselfmanager.wear.workout.ui.SummaryScreen
import com.myselfmanager.wear.core.MainScreen
import com.myselfmanager.wear.core.WatchModule
import com.myselfmanager.wear.core.ui.WatchAccent
import com.myselfmanager.wear.core.ui.WatchTheme
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** The phone app's bundled animations (the tests run from modules/workout/wear/). */
private val BUNDLED_GIFS = File("../src/commonMain/composeResources/files/gifs")

/**
 * The watch screens at the Galaxy Watch6 Classic 43 mm's size (432 px at 340 dpi: 203 dp), written
 * to modules/workout/wear/build/outputs/roborazzi. The round edge is not clipped here: keep content inside the circle.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w203dp-h203dp-small-notlong-round-watch-340dpi")
class WatchShots {
    /** The compose rule's host activity, declared here rather than shipped in the watch APK. */
    @get:Rule(order = 0)
    val hostActivity = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
            // Two animations as the phone sends them; the row's has not arrived yet.
            val gifs = File(app.filesDir, "gifs").apply { mkdirs() }
            listOf(squat.gif, plank.gif).forEach { name -> File(BUNDLED_GIFS, name!!).copyTo(File(gifs, name), overwrite = true) }
            WatchGifs.init(app)
        }
    }

    @get:Rule(order = 1)
    val compose = createComposeRule()

    /** As in the phone's shot of the player: the site shows the two side by side. */
    private val squat = WearExercise(
        id = "0043", name = "Barbell squat", reps = "8–10", rest = "2 min", restSeconds = 120,
        sets = List(3) { WearSet(40.0, 8) }, hint = "Go up to 42.5 kg (+2.5).",
        gif = "0043-qXTaZnJ.gif", muscles = "Glutes · quads, hamstrings, calves, core",
        steps = listOf(
            "Bar on your upper back, feet shoulder-width apart.",
            "Hips back and down until your thighs are parallel.",
            "Knees in line with your feet; drive up through your heels.",
        ),
    )
    private val row = WearExercise(
        id = "0293", name = "Bent-over dumbbell row", reps = "10–12", rest = "90 s", restSeconds = 90,
        sets = List(3) { WearSet(22.0, 12) }, gif = "0293-BJ0Hz5L.gif",
    )
    private val plank = WearExercise(
        id = "0705", name = "Side plank", reps = "30 s per side", rest = "60 s", restSeconds = 60, timedSeconds = 60, sides = 2,
        load = false, sets = List(2) { WearSet() }, gif = "0705-RKjH6Lt.gif", muscles = "Obliques · abs, glutes",
    )
    private val dayA = WearDay("UA", "Workout A", minutes = 55, exercises = listOf(squat, row, plank))
    private val dayB = WearDay("UB", "Workout B", minutes = 48, exercises = listOf(row, plank))
    private val dayC = WearDay("UC", "Easy cardio", easy = true, minutes = 30, exercises = listOf(plank))
    private val plan = WearPlan(
        generatedAt = "2026-11-25T14:32:00+00:00", date = "2026-11-25", planId = "my-1", planName = "Gym", week = 3,
        suggestedDay = "UB", doneToday = listOf("UA"), days = listOf(dayA, dayB, dayC),
    )
    private val t0 = 1_795_629_600_000L
    private val workout = startWorkout(plan, dayA, "2026-11-25", "2026-11-25T18:00:00+00:00")

    /** Every exercise of [workout] done. */
    private val allDoneWorkout get() = workout.exercises.indices.fold(workout) { done, index -> done.checkExercise(index) }

    private fun shot(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            WatchTheme {
                AppScaffold(timeText = {}) { content() }
            }
        }
        // The animations decode off the main thread.
        Thread.sleep(300)
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/wear_$name.png")
    }

    @Test
    fun home() = shot("home") {
        HomeScreen(HomeState(plan = plan, asking = false, phoneInReach = true), dayRows(plan, emptyList(), "2026-11-25"), null, emptyList(), "2026-11-25", {}, {}, {})
    }

    /** The skeleton's main list, with Workout as it shows on it (a fixed line: no phone here). */
    @Test
    fun main() = shot("main") {
        val workout = object : WatchModule by WorkoutWatch {
            @Composable
            override fun status() = workoutStatus(plan, null, emptyList(), "2026-11-25")
        }
        MainScreen(shown = listOf(workout), all = listOf(workout), onOpen = {})
    }

    @Test
    fun mainWithNothingOn() = shot("main_none_on") { MainScreen(shown = emptyList(), all = listOf(WorkoutWatch), onOpen = {}) }

    @Test
    fun homeWaitingForThePhone() = shot("home_no_plan") {
        HomeScreen(HomeState(plan = null, asking = false, phoneInReach = false), emptyList(), null, emptyList(), "2026-11-25", {}, {}, {})
    }

    @Test
    fun day() = shot("day") { DayScreen(dayA, otherInProgress = false, onStart = {}) }

    @Test
    fun exercise() = shot("exercise") { ExerciseScreen(squat, onList = {}) }

    /** How a workout opens: its exercises, to pick one. */
    @Test
    fun start() = shot("start") { SessionScreen(workout, t0, SessionActions()) }

    @Test
    fun set() = shot("set") { SessionScreen(workout, t0, SessionActions(), startOnList = false) }

    /** The second set: Undo takes the first back. */
    @Test
    fun secondSet() = shot("set_second") { SessionScreen(workout.completeSet(t0).skipRest(), t0, SessionActions(), startOnList = false) }

    /** Under a set's screen, a swipe up away: Undo and Cancel. */
    @Test
    fun underTheSet() {
        compose.setContent {
            WatchTheme {
                AppScaffold(timeText = {}) { SessionScreen(workout.completeSet(t0).skipRest(), t0, SessionActions(), startOnList = false) }
            }
        }
        Thread.sleep(300)
        compose.onNodeWithText("Cancel exercise").performScrollTo()
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/wear_set_under.png")
    }

    /** A set without a load: reps alone beside the animation (here the icon: no animation yet). */
    @Test
    fun bodyweightSet() = shot("set_bodyweight") {
        val pushUps = WearExercise(id = "0662", name = "Push-ups", reps = "12", restSeconds = 60, load = false, sets = List(3) { WearSet(reps = 12) })
        SessionScreen(workout.copy(exercises = listOf(WorkoutExercise(pushUps, pushUps.sets)), current = 0), t0, SessionActions(), startOnList = false)
    }

    /** A set with the phone's accent at teal: the watch follows it. */
    @Test
    fun setInTeal() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        WatchAccent.follow(app, "teal")
        try {
            shot("set_teal") { SessionScreen(workout, t0, SessionActions(), startOnList = false) }
        } finally {
            WatchAccent.follow(app, "orange")
        }
    }

    @Test
    fun rest() = shot("rest") { SessionScreen(workout.completeSet(t0), t0 + 36_000, SessionActions()) }

    @Test
    fun timed() = shot("timed") { SessionScreen(workout.focus(2).startTimer(t0), t0 + 41_000, SessionActions()) }

    @Test
    fun pausedTimer() = shot("timed_paused") { SessionScreen(workout.focus(2).startTimer(t0).toggleTimer(t0 + 20_000), t0 + 41_000, SessionActions()) }

    @Test
    fun allDone() = shot("all_done") { SessionScreen(allDoneWorkout, t0, SessionActions()) }

    @Test
    fun aDoneExerciseOpenedFromTheList() = shot("exercise_done") {
        var done = workout
        repeat(3) { done = done.copy(rest = null).completeSet(t0) }
        SessionScreen(done.copy(rest = null), t0, SessionActions(), startOnList = false)
    }

    @Test
    fun aLeftOutExerciseOpenedFromTheList() = shot("exercise_left_out") {
        SessionScreen(workout.completeSet(t0).cancelExercise().copy(rest = null), t0, SessionActions(), startOnList = false)
    }

    /** Back on the list after the squat: ticked, the side plank left out, the rest counting. */
    @Test
    fun list() = shot("exercises") {
        var done = workout
        repeat(3) { done = done.copy(rest = null).completeSet(t0) }
        ExercisesScreen(done.focus(2).cancelExercise().focus(0), {}, {}, {}, {}, now = t0 + 36_000)
    }

    /** The end of the list: undo, then "Finish workout" just above "Discard workout". */
    @Test
    fun listEnd() = shot("exercises_end") {
        val done = workout.completeSet(t0).copy(rest = null)
        // Header, the exercises and undo: "Finish workout" is next.
        val finish = 1 + done.exercises.size + 1
        ExercisesScreen(done, {}, {}, {}, {}, list = androidx.wear.compose.foundation.lazy.rememberScalingLazyListState(initialCenterItemIndex = finish))
    }

    /** The row under way, between two of its sets. */
    @Test
    fun listMidExercise() = shot("exercises_mid") {
        ExercisesScreen(workout.checkExercise(0).focus(1).completeSet(t0).copy(rest = null), {}, {}, {}, {})
    }

    @Test
    fun summary() = shot("summary") {
        SummaryScreen(Finished(allDoneWorkout.toSession("2026-11-25T18:52:00+00:00"), "Workout A", Finished.QUEUED), onClose = {})
    }

    @Test
    fun restBeforeTheRowsAnimationArrives() = shot("rest_no_animation") {
        SessionScreen(workout.completeSet(t0).completeSet(t0).completeSet(t0).focus(1), t0 + 5_000, SessionActions(), startOnList = false)
    }
}
