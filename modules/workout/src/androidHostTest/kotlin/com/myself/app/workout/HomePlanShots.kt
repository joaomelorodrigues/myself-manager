package com.myself.app.workout

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshots of the plan library, of every phase of both plans, and of the home plan in the
 * player. Images land in modules/workout/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myself.app.TestApp::class)
class HomePlanShots {
    @get:Rule
    val rule = createComposeRule()

    private val start = LocalDate.parse("2026-11-09")

    @Test
    fun exerciseHome() = shot("workout-exercise-home") {
        val program = programById(HOME_PLAN_ID)
        val exercises = exercisesFor(program, "EB", 1)
        ExercisePreview(
            title = "${program.name} · Full body B",
            exercises = exercises,
            doses = exercises.map { prescriptionFor(program, 1, it, light = false) },
            index = 8,
            onIndex = {},
            onClose = {},
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun playerTimed() = shot("workout-player-timed") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "ED", false, program).let { session ->
            session.copy(
                startedAt = "2026-11-14T10:00:00Z",
                exercises = session.exercises.mapIndexed { index, exercise ->
                    when {
                        index < 2 -> exercise.copy(sets = exercise.sets.map { it.copy(done = true) })
                        index == 2 -> exercise.copy(sets = exercise.sets.mapIndexed { set, logged -> if (set == 0) logged.copy(done = true, seconds = 30) else logged })
                        else -> exercise
                    }
                },
            )
        }
        player(
            WorkoutUi(
                week = 1, day = "ED", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "session", exerciseIndex = 2,
                work = WorkTimer(exercise = 2, set = 1, left = 18, total = 30),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun playerTimedPerSide() = shot("workout-player-timed-side") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "EB", false, program).copy(startedAt = "2026-11-11T18:00:00Z")
        player(
            WorkoutUi(
                week = 1, day = "EB", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "session", exerciseIndex = 8,
                work = WorkTimer(exercise = 8, set = 0, left = 22, total = 60, sides = 2),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun playerWarmUp() = shot("workout-player-warmup") {
        val program = programById(GYM_PLAN_ID)
        val session = blankSession(start, 1, "GA", false, program).copy(startedAt = "2026-11-09T18:00:00Z")
        player(
            WorkoutUi(
                week = 1, day = "GA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "session",
                work = WorkTimer(exercise = 0, set = 0, left = 212, total = 300),
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun playerReps() = shot("workout-player-home") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "EA", false, program).let { session ->
            session.copy(
                startedAt = "2026-11-09T18:00:00Z",
                exercises = session.exercises.mapIndexed { index, exercise ->
                    when {
                        index < 3 -> exercise.copy(sets = exercise.sets.map { it.copy(done = true, reps = it.reps?.plus(2)) })
                        index == 3 -> exercise.copy(sets = exercise.sets.mapIndexed { set, logged -> if (set == 0) logged.copy(reps = 11, done = true) else logged })
                        else -> exercise
                    }
                },
            )
        }
        player(
            WorkoutUi(
                week = 1, day = "EA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 1).name, session = session, page = "session", exerciseIndex = 3, restLeft = 52, restLabel = "75 s",
            ),
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun listHome() = shot("workout-list-home") {
        val program = programById(HOME_PLAN_ID)
        player(
            WorkoutUi(
                week = 9, day = "EA", planId = program.id, planName = program.name, startDate = start, date = start,
                phaseName = phaseFor(program, 9).name, session = blankSession(start, 9, "EA", false, program), page = "list",
            ),
        )
    }

    @Test
    fun summaryHome() = shot("workout-summary-home") {
        val program = programById(HOME_PLAN_ID)
        val session = blankSession(start, 1, "EA", false, program).let { s ->
            s.copy(
                finishedAt = "2026-11-09T19:00:00+00:00",
                durationMinutes = 54,
                exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, reps = set.reps?.plus(2), seconds = if (set.reps == null) 30 else null) }) },
            )
        }
        player(WorkoutUi(planId = program.id, planName = program.name, startDate = start, date = start, page = "summary", showSummary = true, session = session))
    }

    @Test
    @Config(sdk = [33], qualifiers = "w390dp-h1280dp-xhdpi", application = com.myself.app.TestApp::class)
    fun progressHome() = shot("progress-home") {
        val program = programById(HOME_PLAN_ID)
        val history = listOf(1 to "EA", 1 to "EB", 1 to "EC", 2 to "EA", 2 to "EB").mapIndexed { index, (week, day) ->
            val date = start.plusDays((week - 1) * 7 + listOf("EA", "EB", "EC").indexOf(day) * 2)
            blankSession(date, week, day, false, program).let { s ->
                s.copy(
                    finishedAt = "${date}T19:00:00+00:00",
                    exercises = s.exercises.map { e -> e.copy(sets = e.sets.map { set -> set.copy(done = true, reps = set.reps?.plus(index), seconds = if (set.reps == null) 30 else null) }) },
                )
            }
        }
        ProgressScreen(history = history, program = program, start = start)
    }

    @Composable
    private fun player(state: WorkoutUi) {
        WorkoutScreen(
            state = state,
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

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { HealthSyncTheme(content) }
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
