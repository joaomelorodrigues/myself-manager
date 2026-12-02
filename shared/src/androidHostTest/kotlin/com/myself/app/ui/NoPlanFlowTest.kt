package com.myself.app.ui

import android.app.AlarmManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.export.LisbonTime
import com.myself.app.notify.ReminderScheduler
import com.myself.app.notify.nextTrainingReminder
import com.myself.app.nutri.activeGymDays
import com.myself.app.platform.filesPath
import com.myself.app.workout.ActivePlan
import com.myself.app.workout.CustomPlanFixtures
import com.myself.app.workout.CustomPlanRegistry
import com.myself.app.workout.CustomPlanStore
import com.myself.app.workout.ExerciseGifs
import com.myself.app.workout.GYM_PLAN_ID
import com.myself.app.workout.HOME_PLAN_ID
import com.myself.app.workout.PlanBuilderViewModel
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.WorkoutStore
import com.myself.app.workout.WorkoutViewModel
import com.myself.app.workout.hasPlan
import com.myself.app.ui.theme.HealthSyncTheme
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * A fresh install has no plan: the Workout tab suggests making it ("Create plan", the editor); no
 * workout reminder, no gym days. Once saved there is one plan, always the one trained, edited from
 * the top of the Workout tab. There are no ready-made plans. The real AppShell is drawn, as after
 * onboarding; the images land in shared/build/outputs/roborazzi.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class NoPlanFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    /** The editor's model: the same instance AppShell and WorkoutScreen get from the activity. */
    private var builder: PlanBuilderViewModel? = null

    @Before
    fun setUp() {
        CustomPlanFixtures.catalog()
        CustomPlanFixtures.installGifs(app, online = false)
    }

    @After
    fun tearDown() {
        ExerciseGifs.install(null)
        CustomPlanRegistry.clear()
    }

    @Composable
    private fun Shell(model: WorkoutViewModel) {
        val ui by model.ui.collectAsState()
        val context = app
        builder = viewModel { PlanBuilderViewModel(context) }
        HealthSyncTheme {
            AppShell(
                health = UiState(),
                workout = ui,
                onStartWorkout = model::startWorkout,
                onGrant = {},
                onHealthSettings = {},
                onInstall = {},
                onSync = {},
                onBackfill = {},
                onAllHistory = {},
                onAllowPast = {},
                onTest = {},
                onBattery = {},
                onOtp = {},
                onDismissOtp = {},
                onSubmitOtp = {},
                onClearLog = {},
                onSave = { _, _, _, _, _, _ -> null },
                onFocus = model::focusExercise,
                onToggle = model::toggleSet,
                onBumpKg = model::bumpKg,
                onBumpReps = model::bumpReps,
                onLight = model::setLight,
                onStopRest = model::stopRest,
                onPauseRest = model::pauseRest,
                onFinish = model::finish,
                onBackToList = model::backToList,
                onPickWorkout = model::chooseWorkout,
                onClearWorkoutBanner = model::clearBanner,
                onOpenEditor = model::openEditor,
                onPlansChanged = model::refreshPlan,
            )
        }
    }

    private fun settle() {
        Snapshot.sendApplyNotifications()
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
    }

    private fun SemanticsNodeInteraction.tap() {
        performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun shot(name: String) {
        settle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    @Test
    fun aFreshInstallStartsWithNoPlanAndWorkoutSuggestsMakingOne() {
        val model = WorkoutViewModel(app)
        assertFalse(model.ui.value.hasPlan)
        assertNull(WorkoutStore(app.filesPath).readActive())
        rule.setContent { Shell(model) }
        settle()
        // Today has no workout card: the workout lives in the Workout tab.
        rule.onNodeWithTag("no-plan").assertDoesNotExist()
        rule.onNodeWithContentDescription("Start workout").assertDoesNotExist()
        shot("app-home-no-plan")

        rule.onNodeWithContentDescription("Workout").tap()
        rule.onNodeWithTag("workout-no-plan").assertExists()
        rule.onNodeWithText("Create your workout plan").assertExists()
        rule.onNodeWithContentDescription("Start workout").assertDoesNotExist()
        // Only "Create plan": there are no ready-made plans to offer, nor a list of plans.
        rule.onNodeWithTag("no-plan-library").assertDoesNotExist()
        shot("app-workout-no-plan")

        // "Create plan": the editor, on a new plan.
        rule.onNodeWithTag("no-plan-create").tap()
        assertEquals("editor", model.ui.value.page)
        val draft = builder!!.ui.value.draft
        assertNotNull(draft)
        assertFalse(builder!!.ui.value.stored)
        rule.onNodeWithText("Your plan").assertExists()
        shot("app-workout-create-plan")
    }

    @Test
    fun yourPlanIsAlwaysTheOneTrained() {
        val plan = CustomPlanFixtures.plan().also { CustomPlanStore(app.filesPath).save(it) }
        // An old phone that still names a ready-made plan (or none): your plan takes its place.
        WorkoutStore(app.filesPath).writeActive(ActivePlan(GYM_PLAN_ID, LisbonTime.today().toString()))
        val model = WorkoutViewModel(app)
        assertEquals(plan.id, model.ui.value.planId)
        assertEquals(plan.id, WorkoutStore(app.filesPath).readActive()?.planId)
        rule.setContent { Shell(model) }
        settle()
        rule.onNodeWithContentDescription("Workout").tap()
        rule.onNodeWithTag("workout-no-plan").assertDoesNotExist()
        rule.onNodeWithContentDescription("Start workout").assertExists()
        // No plan to see, change or start: only "Edit plan".
        rule.onNodeWithContentDescription("View plan").assertDoesNotExist()
        rule.onNodeWithContentDescription("Change plan").assertDoesNotExist()
        rule.onNodeWithTag("workout-edit").assertExists()
        // The suggested workout is the first, as nothing was done yet.
        assertEquals(plan.days.first().id, model.ui.value.day)
        // Nothing trained this week: no gym days for nutrition yet.
        assertTrue(activeGymDays(app).isEmpty())
        shot("app-workout-your-plan")
    }

    @Test
    fun editPlanOpensYourPlanAndSavingGoesBackToWorkout() {
        val plan = CustomPlanFixtures.plan().also { CustomPlanStore(app.filesPath).save(it) }
        val model = WorkoutViewModel(app)
        rule.setContent { Shell(model) }
        settle()
        rule.onNodeWithContentDescription("Workout").tap()
        rule.onNodeWithTag("workout-edit").tap()
        assertEquals("editor", model.ui.value.page)
        assertEquals(plan.id, builder!!.ui.value.draft?.id)
        assertTrue(builder!!.ui.value.stored)
        // Unchanged: nothing to save, the X goes back.
        rule.onNodeWithTag("plan-save").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").tap()
        assertEquals("list", model.ui.value.page)

        // A changed name for a workout: "Save" saves it and the Workout tab shows it at once.
        rule.onNodeWithTag("workout-edit").tap()
        builder!!.updateDay(plan.days[0].id, "Push day", easy = false)
        settle()
        rule.onNodeWithTag("plan-save").tap()
        assertEquals("list", model.ui.value.page)
        assertEquals("Push day", CustomPlanStore(app.filesPath).find(plan.id)!!.days[0].label)
        // On the workout's chip and on its card.
        assertEquals(2, rule.onAllNodesWithText("Push day").fetchSemanticsNodes().size)
        assertEquals(plan.id, model.ui.value.planId)
    }

    @Test
    fun aWorkoutAskedForWithoutAPlanShowsTheChoice() {
        // A reminder tapped, or "Create plan" in Progress.
        val model = WorkoutViewModel(app)
        model.startWorkout()
        assertEquals("list", model.ui.value.page)
        assertNull(model.ui.value.planId)
        assertTrue(model.ui.value.session.exercises.isEmpty())
    }

    @Test
    fun noPlanMeansNoWorkoutRemindersAndNoGymDays() {
        WorkoutViewModel(app)
        assertTrue(activeGymDays(app).isEmpty())
        val now = LocalDateTime(LisbonTime.today(), LocalTime(9, 0))
        assertNull(nextTrainingReminder(WorkoutStore(app.filesPath).readActive(), now, 18, 0))
        assertFalse(ReminderScheduler.stillWanted(app, ReminderScheduler.ACTION_TRAIN))
        assertFalse(ReminderScheduler.stillWanted(app, ReminderScheduler.ACTION_MORNING))
        ReminderScheduler.reschedule(app)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .mapNotNull { shadowOf(it.operation).savedIntent.action }
        assertFalse(alarms.toString(), ReminderScheduler.ACTION_TRAIN in alarms || ReminderScheduler.ACTION_MORNING in alarms)
        // A ready-made plan brings none; a plan of yours does.
        WorkoutStore(app.filesPath).writeActive(ActivePlan(GYM_PLAN_ID, LisbonTime.today().toString()))
        assertNull(nextTrainingReminder(WorkoutStore(app.filesPath).readActive(), now, 18, 0))
        CustomPlanFixtures.activate(app, CustomPlanFixtures.plan(), LisbonTime.today())
        assertNotNull(nextTrainingReminder(WorkoutStore(app.filesPath).readActive(), now, 18, 0))
    }

    @Test
    fun anUpdatedPhoneWithWorkoutsKeepsItsPlanOfYours() {
        // Saved by the app before "no plan" existed: workouts on the phone, no active-plan file.
        val plan = CustomPlanFixtures.plan().also { CustomPlanStore(app.filesPath).save(it) }
        val store = WorkoutStore(app.filesPath)
        store.save(WorkoutSession(date = "2026-11-09", week = 1, day = "Uforca1", planId = plan.id, planName = plan.name, finishedAt = "2026-11-09T19:00:00Z"))
        val model = WorkoutViewModel(app)
        assertEquals(plan.id, model.ui.value.planId)
        assertEquals(plan.id, store.readActive()?.planId)
        // The next workout is suggested: after Workout A comes Workout B (unless one was started today).
        assertEquals("Uforca2", model.ui.value.day)
    }

    @Test
    fun anUpdatedPhoneThatTrainedAReadyMadePlanHasNoPlan() {
        val store = WorkoutStore(app.filesPath)
        store.save(WorkoutSession(date = "2026-11-09", week = 1, day = "EA", planId = HOME_PLAN_ID, planName = "Home", finishedAt = "2026-11-09T19:00:00Z"))
        val model = WorkoutViewModel(app)
        assertNull(model.ui.value.planId)
        // Its workouts stay in the history.
        assertEquals(1, model.ui.value.history.size)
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
