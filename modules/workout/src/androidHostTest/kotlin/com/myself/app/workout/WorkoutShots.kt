package com.myself.app.workout

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.modules.nasProblems
import com.myself.app.platform.filesPath
import com.myself.app.store.SyncLogEntry
import com.myself.app.ui.ModuleSettingsPage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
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
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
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
            doses = day.exercises.map { prescriptionFor(program, 1, it, light = false) },
            index = 3,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutEffort() = shot("workout-effort") {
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
                light = false,
                page = "list",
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

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutPlayer() = shot("workout-player") { playerShot(done = false) }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun workoutPlayerDone() = shot("workout-player-done") { playerShot(done = true) }

    /** The workout's exercises: two done, the third under way, a rest counting. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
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
                session = blankSession(start, 1, "GA", false, program).let { session ->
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
            onLight = {},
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
                session = blankSession(start, 1, "GA", false, program).let { session ->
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
            onLight = {},
            onStopRest = {},
            onFinish = {},
            onBackToList = {},
        )
    }

    /** The plan's page on a narrow phone, with everything beside its title: Edit plan, Progress, settings and the X. */
    @Test
    @Config(sdk = [33], qualifiers = "w360dp-h800dp-xhdpi", application = com.myself.app.TestApp::class)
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
                session = blankSession(start, 1, "GA", false, program),
                page = "list",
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
            onLight = {},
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

    @Test
    fun workoutSummary() = shot("workout-summary") {
        val program = programById(GYM_PLAN_ID)
        val start = LocalDate.parse("2026-11-09")
        val session = blankSession(start, 1, "GA", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 48,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, kg = 40.0, reps = 8) }) },
            )
        }
        WorkoutScreen(
            state = WorkoutUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "summary", showSummary = true, session = session),
            onStart = {}, onFocus = {}, onToggle = { _, _ -> }, onBumpKg = { _, _, _ -> }, onBumpReps = { _, _, _ -> },
            onLight = {}, onStopRest = {}, onFinish = {}, onBackToList = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1200dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsWorkout() = shot("settings-workout") { ModuleSettingsPage(WorkoutModule, onClose = {}) }

    /** Workout's NAS group with the NAS set up, after it met the NAS out of reach. */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h700dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsWorkoutNas() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        app.nasProblems().worked(WorkoutModule.id, "2026-12-01T15:26:55+00:00")
        app.nasProblems().setConnection(WorkoutModule.id, "The NAS can't be reached. Your data stays on the phone.")
        shot("settings-workout-nas") {
            Column(Modifier.padding(16.dp)) {
                com.myself.app.modules.ModuleNasSettings(WorkoutModule, settings = shotNas)
            }
        }
        app.nasProblems().clear(WorkoutModule.id)
    }

    /**
     * Workout's history in its NAS group: only its own lines (not Health's), a failure's technical
     * detail behind a tap, and **Clear** dropping only its lines.
     */
    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1100dp-xhdpi", application = com.myself.app.TestApp::class)
    fun settingsWorkoutNasHistory() {
        val app = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.app.Application>()
        val store = com.myself.app.store.LocalHealthStore(app.filesPath)
        val today = com.myself.app.platform.localDateNow()
        store.appendLog(SyncLogEntry("${today}T09:00:00Z", "periodic", true, "Uploaded 2 days.", uploaded = listOf("a", "b"), module = "Health"))
        store.appendLog(SyncLogEntry("${today}T09:00:00Z", "periodic", true, "Workouts uploaded: 2.", module = "Workout"))
        store.appendLog(SyncLogEntry("${today}T10:00:00Z", "manual", false, "Could not reach the NAS. DSM response: {\"error\":{\"code\":119}}", module = "Workout"))
        shot("settings-workout-nas-history") {
            Column(Modifier.padding(16.dp)) {
                com.myself.app.modules.ModuleNasSettings(WorkoutModule, settings = shotNas)
            }
        }
        rule.onNodeWithContentDescription("History, closed").performClick()
        // The lines are read off the main thread.
        rule.waitUntil(5_000) { rule.onAllNodesWithText("Failed · Manual").fetchSemanticsNodes().isNotEmpty() }
        // Health's line, at the same time and as scheduled, is not Workout's.
        rule.onAllNodesWithText("Done · Scheduled").assertCountEquals(1)
        rule.onNodeWithText("Failed · Manual").performClick()
        rule.onNodeWithText("Technical detail").assertExists()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "settings-workout-nas-history.png"))
        rule.onNodeWithText("Clear").performClick()
        // The dialog's button, after the one that opened it.
        rule.onAllNodesWithText("Clear").onLast().performClick()
        rule.waitUntil(5_000) { rule.onAllNodesWithText("No attempts yet.").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(listOf("Health"), store.log().map { it.module })
        store.clearLog("Health")
    }

    private val shotNas = com.myself.app.settings.NasSettings(
        baseUrl = "https://nas.example:5001",
        username = "alex",
        password = "secret",
        destinationFolder = "/MyHealth/Samsung Health",
        trustSelfSigned = true,
    )

    /** Sample data only (Alex, Sam, example.com). Images land in modules/workout/build/outputs/roborazzi. */
    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent {
            // No password store here: the modules' NAS groups show a NAS that is not set up.
            androidx.compose.runtime.CompositionLocalProvider(
                com.myself.app.modules.LocalNasSettings provides com.myself.app.settings.NasSettings.defaults(),
            ) { HealthSyncTheme(content) }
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
