package com.myself.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.lists.ListsModule
import com.myself.app.mind.MindModule
import com.myself.app.nutri.NutriModule
import com.myself.app.workout.WorkoutModule
import com.myself.app.modules.moduleSwitches
import com.myself.app.modules.nasProblems
import com.myself.app.modules.remindersOff
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.filesPath
import com.myself.app.tasks.Task
import com.myself.app.tasks.TasksFile
import com.myself.app.tasks.TasksStore
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * The real AppShell as the skeleton modules are installed in: Home with a card for each module
 * that is on and no bottom bar or More; a card opens its module and the module's X goes back Home.
 * Settings → Modules turns modules off and on: off, a module leaves Home, its reminders and (Lists)
 * the shares, which say where to turn it on.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ModulesFlowTest {
    @get:Rule
    val rule = createComposeRule()

    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @After
    fun tearDown() {
        AppEvents.shared.value = null
        AppEvents.openModule.value = null
        app.nasProblems().set(WorkoutModule.id, null)
    }

    @Composable
    private fun Shell() {
        HealthSyncTheme {
            AppShell(
                health = UiState(),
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

    /** From Home: Settings (the gear) → Modules → the module's switch. */
    private fun switchModule(title: String) {
        rule.onNodeWithContentDescription("Settings").tap()
        rule.onNodeWithContentDescription("Modules, closed").tap()
        rule.onNodeWithContentDescription(title).tap()
    }

    /** Each module's card on Home, in the order of Modules.all. */
    private val cards = listOf("home-workout", "home-nutri", "home-tasks", "home-lists", "home-network", "home-mind", "home-vitals")

    @Test
    fun aModulesNasProblemShowsOnItsOwnCardUntilItIsCleared() {
        app.nasProblems().set(WorkoutModule.id, "1 workout isn't on the NAS yet. The NAS account can't write to this folder.")
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("1 workout isn't on the NAS yet. The NAS account can't write to this folder.").assertExists()
        shot("home_nas_problem")
        // A later upload that works clears it, even from a sync in the background.
        app.nasProblems().set(WorkoutModule.id, null)
        settle()
        rule.onNodeWithText("1 workout isn't on the NAS yet", substring = true).assertDoesNotExist()
    }

    @Test
    fun homeIsTheSkeletonWithACardForEveryModule() {
        rule.setContent { Shell() }
        settle()
        cards.forEach { rule.onNodeWithTag(it).assertExists() }
        // No bottom bar and no More: every module is on Home.
        listOf("Today", "Workout", "Nutrition", "Progress", "More").forEach { rule.onNodeWithContentDescription(it).assertDoesNotExist() }
        shot("home-skeleton")
    }

    @Test
    fun listsTurnedOffLeaveHomeAndSharesSayWhereToTurnThemOn() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-lists").assertExists()

        switchModule(ListsModule.title)
        assertFalse(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("Off: Lists").assertExists()
        shot("settings-modules-lists-off")
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-lists").assertDoesNotExist()

        AppEvents.shared.value = "https://letterboxd.com/film/dune-part-two/"
        settle()
        assertNull(AppEvents.shared.value)
        rule.onNodeWithText("Turn on Lists in Settings → Modules to keep what you share.").assertExists()
        rule.onNodeWithTag("lists").assertDoesNotExist()
    }

    @Test
    fun listsTurnedBackOnTakeSharesAgain() {
        app.moduleSwitches().set(ListsModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-lists").assertDoesNotExist()

        switchModule(ListsModule.title)
        assertTrue(app.moduleSwitches().isOn(ListsModule.id))
        rule.onNodeWithText("All on").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-lists").assertExists()

        AppEvents.shared.value = "Milk"
        settle()
        rule.onNodeWithTag("lists").assertExists()
    }

    @Test
    fun mindTurnedOffLeavesHomeAndItsReminders() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-mind").assertExists()
        assertTrue(app.remindersOff().isEmpty())

        switchModule(MindModule.title)
        assertFalse(app.moduleSwitches().isOn(MindModule.id))
        assertEquals(setOf(ReminderScheduler.ACTION_MIND, ReminderScheduler.ACTION_WELLBEING), app.remindersOff())
        rule.onNodeWithText("Off: Mind").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-mind").assertDoesNotExist()
        shot("home-mind-off")
    }

    @Test
    fun aCardOpensItsModuleAndItsXGoesBackHome() {
        TasksStore(app.filesPath).write(TasksFile(tasks = listOf(Task(id = "t1", name = "Call the plumber"))))
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-mind").tap()
        rule.onNodeWithTag("home-mind").assertDoesNotExist()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-mind").assertExists()

        rule.onNodeWithText("1 task to do").assertExists()
        rule.onNodeWithTag("home-tasks").tap()
        rule.onNodeWithText("Call the plumber").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-tasks").assertExists()
    }

    @Test
    fun workoutOpensProgressBesideItsTitle() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("No plan yet").assertExists()
        rule.onNodeWithTag("home-workout").tap()
        rule.onNodeWithTag("workout-no-plan").assertExists()
        rule.onNodeWithContentDescription("Progress").tap()
        rule.onNodeWithText("Progress").assertExists()
        shot("workout-progress")
        // Progress goes back to Workout, Workout back Home.
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("workout-no-plan").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-workout").assertExists()
    }

    @Test
    fun aWorkoutReminderOpensWorkoutWhileItIsOn() {
        rule.setContent { Shell() }
        settle()
        AppEvents.openModule.value = WorkoutModule.id
        settle()
        assertNull(AppEvents.openModule.value)
        rule.onNodeWithTag("workout-no-plan").assertExists()
    }

    @Test
    fun aWorkoutReminderOpensNothingWithWorkoutOff() {
        app.moduleSwitches().set(WorkoutModule.id, on = false)
        rule.setContent { Shell() }
        settle()
        AppEvents.openModule.value = WorkoutModule.id
        settle()
        assertNull(AppEvents.openModule.value)
        rule.onNodeWithTag("workout-no-plan").assertDoesNotExist()
        rule.onNodeWithTag("home-mind").assertExists()
    }

    @Test
    fun workoutAndNutritionTurnedOffLeaveHomeAndTheirReminders() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithTag("home-workout").assertExists()
        rule.onNodeWithTag("home-nutri").assertExists()
        rule.onNodeWithText("Your day").assertExists()

        switchModule(WorkoutModule.title)
        rule.onNodeWithContentDescription(NutriModule.title).tap()
        assertFalse(app.moduleSwitches().isOn(WorkoutModule.id))
        assertFalse(app.moduleSwitches().isOn(NutriModule.id))
        rule.onNodeWithText("Off: Workout, Nutrition").assertExists()
        val off = app.remindersOff()
        listOf(ReminderScheduler.ACTION_TRAIN, ReminderScheduler.ACTION_MORNING, ReminderScheduler.ACTION_MEAL, ReminderScheduler.ACTION_FAST_OPEN)
            .forEach { assertTrue(it, it in off) }
        assertFalse(ReminderScheduler.ACTION_BED in off)

        // Their reminders leave Settings too; bedtime and the NAS alerts stay.
        rule.onNodeWithContentDescription("Reminders, closed").tap()
        rule.onNodeWithText("Training day reminder").assertDoesNotExist()
        rule.onNodeWithText("Next meal").assertDoesNotExist()
        rule.onNodeWithText("Window opening").assertDoesNotExist()
        rule.onNodeWithText("Bedtime").assertExists()
        rule.onNodeWithText("NAS alerts").assertExists()

        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-workout").assertDoesNotExist()
        rule.onNodeWithTag("home-nutri").assertDoesNotExist()
        // No module that is on has a part in the day.
        rule.onNodeWithText("Your day").assertDoesNotExist()
        shot("home-workout-nutrition-off")
    }

    @Test
    fun theNextMealOnHomeOpensItsRecipeAndNutritionGoesBackHome() {
        rule.setContent { Shell() }
        settle()
        rule.onNodeWithText("Next meal").tap()
        // The recipe, on Nutrition's page; its X goes back to Nutrition, Nutrition's back Home.
        rule.onNodeWithContentDescription("More servings").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithText("Nutrition").assertExists()
        rule.onNodeWithContentDescription("Close").tap()
        rule.onNodeWithTag("home-nutri").assertExists()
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
