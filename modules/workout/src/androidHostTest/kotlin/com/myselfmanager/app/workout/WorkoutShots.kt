package com.myselfmanager.app.workout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.myselfmanager.app.ui.ModuleSettingsPage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of Workout: the plan's page, the player, the summary, Progress and Workout's settings. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class WorkoutShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun workoutExercise() = shot("workout-exercise") {
        val program = programById(GYM_PLAN_ID)
        val day = program.days.first()
        ExercisePreview(
            title = "${day.label} · Week 1",
            exercises = day.exercises,
            doses = day.exercises.map { prescriptionFor(program, 1, it) },
            index = 3,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun workoutPlan() = shot("workout-plan") {
        val program = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Phase 1 · Base and technique",
                page = "list",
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

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun workoutPlayer() = shot("workout-player") { playerShot(done = false) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun workoutPlayerDone() = shot("workout-player-done") { playerShot(done = true) }

    /** The workout's exercises: two done, the third under way, a rest counting. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun workoutExercises() = shot("workout-exercises") { playerShot(done = false, page = "exercises") }

    @androidx.compose.runtime.Composable
    private fun playerShot(done: Boolean, page: String = "session") {
        val program = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Phase 1 · Base and technique",
                exerciseIndex = 2,
                session = blankSession(start, 1, "GA", program).let { session ->
                    session.copy(
                        exercises = session.exercises.mapIndexed { index, exercise ->
                            if (index < 2) {
                                exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                            } else if (index == 2) {
                                exercise.copy(
                                    sets = exercise.sets.mapIndexed { setIndex, set ->
                                        set.copy(done = done || (page == "exercises" && setIndex == 0), kg = 40.0, reps = 8)
                                    },
                                )
                            } else {
                                exercise
                            }
                        },
                    )
                },
                page = page,
                restLeft = if (page == "exercises") 74 else null,
                restLabel = if (page == "exercises") "2 min" else null,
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

    @Test
    fun workout() = shot("workout") {
        val program = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                phaseName = "Phase 1 · Base and technique",
                exerciseIndex = 2,
                session = blankSession(start, 1, "GA", program).let { session ->
                    session.copy(
                        exercises = session.exercises.mapIndexed { index, exercise ->
                            if (index < 2) {
                                exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                            } else if (index == 2) {
                                exercise.copy(
                                    sets = exercise.sets.mapIndexed { setIndex, set ->
                                        set.copy(done = setIndex == 0, kg = 40.0, reps = 8)
                                    },
                                )
                            } else {
                                exercise
                            }
                        },
                    )
                },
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

    /** The plan's page on a narrow phone, with everything beside its title: Progress, settings and the X. */
    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h800dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun workoutHeader() = shot("workout-header") {
        val program = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        WorkoutScreen(
            state = WorkoutUi(
                week = 1,
                day = "GA",
                planId = program.id,
                planName = program.name,
                startDate = start,
                date = start,
                session = blankSession(start, 1, "GA", program),
                page = "list",
            ),
            onStart = {},
            onFocus = {},
            onToggle = { _, _ -> },
            onBumpKg = { _, _, _ -> },
            onBumpReps = { _, _, _ -> },
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
            onProgress = {},
            onSettings = {},
            onClose = {},
        )
    }

    /** The Workout tab with no plan: the same card as on Today under the tab's title. */
    @Test
    fun workoutNoPlan() = shot("workout-no-plan") {
        WorkoutScreen(
            state = WorkoutUi(page = "list"),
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

    @Test
    fun progressNoPlan() = shot("progress-no-plan") {
        ProgressScreen(history = emptyList(), program = null, start = LocalDate.parse("2026-11-09"))
    }

    @Test
    fun progressEmpty() = shot("progress-empty") {
        ProgressScreen(history = emptyList(), program = programById(GYM_PLAN_ID), start = LocalDate.parse("2026-11-09"))
    }

    @Test
    fun progressScreen() = shot("progress") {
        val sets = listOf(LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true), LoggedSet(60.0, 8, true))
        // The first two were saved with the first 12-week plan; they carry over to the gym plan.
        val history = listOf(
            WorkoutSession(
                date = "2026-11-09",
                week = 1,
                day = "A",
                finishedAt = "2026-11-09T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0043", "Barbell squat", "squat", sets = sets)),
            ),
            WorkoutSession(
                date = "2026-11-11",
                week = 1,
                day = "B",
                finishedAt = "2026-11-11T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0085", "Romanian deadlift", "rdl", sets = sets)),
            ),
            WorkoutSession(
                date = "2026-11-16",
                week = 2,
                day = "GA",
                planId = GYM_PLAN_ID,
                finishedAt = "2026-11-16T19:00:00+00:00",
                exercises = listOf(LoggedExercise("0043", "Barbell squat", "squat", sets = listOf(LoggedSet(70.0, 6, true), LoggedSet(70.0, 6, true)))),
            ),
        )
        ProgressScreen(history = history, program = programById(GYM_PLAN_ID), start = LocalDate.parse("2026-11-09"))
    }

    @androidx.compose.runtime.Composable
    private fun summary(earlierKg: Double?) {
        val program = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val session = blankSession(start, 1, "GA", program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 48,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, kg = 40.0, reps = 8) }) },
            )
        }
        val history = listOfNotNull(
            earlierKg?.let { kg ->
                session.copy(date = "2026-11-02", exercises = session.exercises.map { e -> e.copy(sets = e.sets.map { it.copy(kg = kg) }) })
            },
        )
        WorkoutScreen(
            state = WorkoutUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "summary", showSummary = true, session = session, history = history),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    /** Three records, and the rest a tap away. */
    @Test
    fun workoutSummary() {
        shot("workout-summary") { summary(earlierKg = 35.0) }
        rule.onAllNodesWithText("· 40 kg", substring = true).assertCountEquals(3)
        rule.onNodeWithText("and 7 more").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.onAllNodesWithText("· 40 kg", substring = true).assertCountEquals(10)
    }

    /** The first session ever: nothing to beat, so no word about records. */
    @Test
    fun workoutSummaryFirst() {
        shot("workout-summary-first") { summary(earlierKg = null) }
        rule.onNodeWithText("record", substring = true, ignoreCase = true).assertDoesNotExist()
    }

    /** The player's "More": how to do it, one more set, the notes and Cancel exercise. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun workoutPlayerMore() {
        rule.setContent { HealthSyncTheme { playerShot(done = false) } }
        // The notes field's cursor never lets the clock rest: it is moved by hand.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("More").performSemanticsAction(SemanticsActions.OnClick)
        Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(600)
        captureScreenRoboImage(File(dir, "workout-player-more.png"))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun settingsWorkout() = shot("settings-workout") { ModuleSettingsPage(WorkoutModule, onClose = {}) }

    /** Workout's Sync group, before anyone signed in there. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h700dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
    fun settingsWorkoutServer() {
        shot("settings-workout-server") {
            Column(Modifier.padding(16.dp)) {
                com.myselfmanager.app.server.ModuleServerSettings(WorkoutModule)
            }
        }
        rule.onNodeWithText("Server alerts").assertDoesNotExist()
    }

    /** Sample data only (Alex, Sam, example.com). Images land in modules/workout/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            HealthSyncTheme(content)
        }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
